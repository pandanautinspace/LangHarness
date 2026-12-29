package app.cinqpyat

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

private class FakeSpeech(var hears: Boolean = true) : Speech {
    val said = mutableListOf<String>()
    var next: Hearing = Hearing.Nothing
    override fun hasVoice(lang: Lang) = true
    override fun say(text: String, lang: Lang, slow: Boolean, pitch: Float, then: () -> Unit) { said += text }
    override fun canHear(lang: Lang) = hears
    override fun listen(lang: Lang, result: (Hearing) -> Unit) = result(next)
    override fun stop() {}
    var takes = mutableListOf<Take?>(Take(Wav.of(ByteArray(Wav.RATE * 2 * 7)), false))
    private var result: ((Take?) -> Unit)? = null
    override fun record(result: (Take?) -> Unit) { this.result = result }
    override fun recorded() { result?.invoke(if (takes.size > 1) takes.removeAt(0) else takes[0]) }
}

private class FakeTutor(override val ready: Boolean = true) : Tutor {
    var asked = mutableListOf<String>()
    var deaf = 0
    override suspend fun hints(lang: Lang, level: Level, f: Finish, answer: String) = listOf(Hint("oui", "Say what went wrong.")).also { asked += "hints $answer" }
    override suspend fun mark(lang: Lang, level: Level, f: Finish, answer: String, take: Take?): Mark? {
        asked += if (take == null) "mark $answer" else "listen ${take.seconds}"
        if (take != null) return Mark(64, 80, 55, 70, "You asked politely.", listOf(Fix("мой место", "моё место", "Место is neuter.", Sort.GRAMMAR)), "Извините, это моё место.",
            Listened(if (deaf-- > 0) "" else "Извините, это мой место.", 58, 66, listOf(Sound("место", "The first е sounded like “ay”. Make it short: MYES-ta.")), "Make the stressed vowel longer than the others."))
        return Mark(72, 80, 60, 75, "“oui” is friendly.", listOf(Fix("j'ai avais", "j'avais", "One verb is enough here.", Sort.GRAMMAR)), "Oui, j'avais mal compris.")
    }
    override suspend fun explain(article: Article, words: List<String>) = words.map { Gloss(it, "meaning of $it") }
    override suspend fun articles(lang: Lang) = listOf(Samples.article, Samples.article.copy(title = "Un second article", link = "https://example.org/2"))
    override suspend fun prepare(article: Article): String? = null
}

/** Draws real screens to app/build/shots, and plays whole lessons through the real UI. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private val speech = FakeSpeech()

    private fun shot(name: String) {
        rule.waitForIdle()
        val f = File("build/shots/$name.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun seeded() = app.store.also { st ->
        st.welcome()
        st.edit {
            st[Lang.FR].apply { on = true; placed = true; floatArrayOf(2.4f, 1.3f, 1.6f, 1.9f).copyInto(ability); done += listOf("future", "past", "hello"); days += listOf(today() - 1, today() - 2, today() - 4) }
            st[Lang.RU].apply { on = true; placed = true }
        }
    }

    private fun show(lang: Lang = Lang.FR, dark: Boolean = false, content: @Composable () -> Unit) {
        if (dark) RuntimeEnvironment.setQualifiers("+night")
        rule.setContent { AppTheme { InLanguage(lang, dark, content) } }
    }

    @Test fun pictures() {
        show { Column {
            pictureNames.chunked(4).forEachIndexed { r, row -> Row { row.forEach { n ->
                val p = palette(if (r % 2 == 0) Lang.FR else Lang.RU, false)
                Picture(n, p, Modifier.size(96.dp).background(p.hue).padding(6.dp))
            } } }
        } }
        shot("pictures")
        assertTrue(app.courses.values.flatMap { it.chapters }.all { it.picture in pictureNames })
    }

    @Test fun welcome() { app.store.edit { app.store[Lang.FR].on = true }; show { Welcome(app.store) {} }; shot("welcome") }

    private fun main(tab: Tab, name: String, dark: Boolean = false) {
        seeded()
        shelve()
        show(dark = dark) { MainScreen(app.store, app.courses, speech, FakeTutor(), true, tab, {}, {}, { _, _ -> }, {}, {}, {}, Account(available = true, name = "you@example.com")) }
        shot(name)
    }

    /** One lesson done, one waiting, a real text, and something that was hard. */
    private fun shelve() = app.store.also { st ->
        val lesson = Writer.check(Samples.french, Lang.FR, null)
        st.put("fr-1-0", lesson); st.put("fr-1-1", lesson); st.put("fr-1-2", Real.check(Samples.help, Samples.article))
        st.put("ru-1-0", Writer.check(Samples.russian, Lang.RU, app.words))
        st.edit {
            st[Lang.FR].apply {
                written["fr-1-0"] = Entry("fr-1-0", "Un colis perdu", "A lost parcel", Level.B1, "situation", null, listOf(Skill.READ, Skill.WRITE), done = today() - 1, score = 78)
                written["fr-1-1"] = Entry("fr-1-1", "Le mauvais café", "The wrong café", Level.B1, "story", "past", listOf(Skill.LISTEN, Skill.WRITE))
                written["fr-1-2"] = Entry("fr-1-2", "Le phare", "A village and its lighthouse.", Level.B1, Path.REAL, null, listOf(Skill.READ), link = Samples.article.link)
                seconds[today()] = 260
                listOf(Point(Sort.WORD, "faute de quoi", "failing which"), Point(Sort.GRAMMAR, "avait lu", "had read")).forEach { hard[it.key] = Hard(it, Exercise.recall(it, Lang.FR), due = today()) }
            }
            st[Lang.RU].written["ru-1-0"] = Entry("ru-1-0", "Где моё ме${STRESS}сто?", "Where is my seat?", Level.A1, "situation", null, listOf(Skill.READ, Skill.SPEAK))
        }
    }

    private fun tap(text: String) { rule.onAllNodes(hasText(text) and hasClickAction()).onFirst().let { n -> runCatching { n.performScrollTo() }; n.performClick() }; rule.waitForIdle() }
    private fun type(text: String) = text.lowercase().filter { it.isLetter() || it in " '-" }.forEach { ch -> if (ch == ' ') tap("space") else rule.onNode(hasText(ch.toString()) and hasClickAction()).performClick() }

    /** Plays a run through the real screens, answering right except where [wrong] says so. */
    private fun run(lang: Lang, id: String, tutor: FakeTutor, name: String, wrong: Int = -1): Run {
        speech.hears = false
        seeded(); shelve()
        val s = app.store[lang]
        val e = s.written.getValue(id)
        val content = app.store.content(id)!!
        val run = if (e.form == Path.REAL) Run.reading(e, Reading.parse(content)) else Run.lesson(e, Written.parse(content), s, today())
        var finished by mutableStateOf(false)
        show(lang) { if (finished) RunDoneScreen(app.store, run) {} else RunScreen(app.store, run, speech, tutor, { finished = true }, {}) }
        var guard = 0
        while (!run.done && guard++ < 40) when (val step = run.step!!) {
            Step.Cover -> { shot("$name-cover"); tap(if (run.reading != null) "Read it" else if (run.listen) "Listen" else "Read") }
            Step.Piece -> { shot("$name-piece"); tap(run.lesson!!.question.answer); shot("$name-piece-text"); tap("Continue") }
            Step.Notice -> { shot("$name-notice"); tap("Got it") }
            is Step.Practice -> {
                val x = step.exercise
                val miss = run.at == wrong
                when (x.way) {
                    Way.CHOOSE -> tap(if (miss) x.options.first { it != x.answer } else x.answer)
                    Way.BUILD -> { x.answer.tiles().forEach { w -> rule.onAllNodes(hasText(w) and hasClickAction()).onLast().performClick() }; tap("Check") }
                    Way.SAY -> { tap("I've said it. Let me compare"); tap("Sounded right") }
                    else -> { type(if (miss) "oui" else x.answer.spoken()); if (run.at < 6) shot("$name-${x.way}"); tap("Check") }
                }
                shot("$name-${x.way}-after"); tap("Continue")
            }
            Step.Last -> if (run.lesson!!.finish.skill == Skill.WRITE) {
                type("oui"); shot("$name-write"); tap("Check it")
                if (tutor.ready) { shot("$name-hints"); type("oui"); tap("Get my score"); shot("$name-mark"); tap("Continue") } else { shot("$name-alone"); tap("Continue") }
            } else {
                shot("$name-warm"); tap("I've said them"); shot("$name-say")
                fun press(what: String) { rule.onNodeWithContentDescription(what).performScrollTo().performClick(); rule.waitForIdle() }
                if (!tutor.ready) { press("Speak"); tap("Continue") }
                else {
                    press("Record"); shot("$name-recording"); press("Stop"); shot("$name-recorded"); tap("Get my score")
                    if (tutor.asked.size == 1 && run.mark == null) { shot("$name-unheard"); press("Record"); press("Stop"); tap("Get my score") }
                    shot("$name-mark"); tap("Continue")
                }
            }
            Step.Alone -> {
                shot("$name-alone-0")
                rule.onNodeWithText("Au bout", substring = true).performTouchInput { click(androidx.compose.ui.geometry.Offset(30f, 20f)) }
                shot("$name-read"); tap("I've read it")
            }
            is Step.Answer -> { tap(if (run.at == wrong) step.ask.question.wrong[0] else step.ask.question.answer); shot("$name-answer"); tap("Continue") }
            Step.Second -> { tap("Explain it"); shot("$name-second"); tap("Finish") }
        }
        assertTrue("stuck on ${run.step}", run.done)
        shot("$name-done")
        assertTrue(today() in s.days); assertNotNull(e.done)
        return run
    }

    @Test fun writtenLesson() {
        val tutor = FakeTutor()
        val run = run(Lang.FR, "fr-1-1", tutor, "written", wrong = 4)
        val s = app.store[Lang.FR]
        assertEquals(listOf("hints oui", "mark ouioui"), tutor.asked)
        assertEquals("a missed exercise comes back once", 1, run.steps.count { it is Step.Practice && it.again })
        assertTrue("j'avais" in s.hard); assertEquals("ouioui", s.written.getValue("fr-1-1").mine)
        assertTrue("past" in s.done)
    }
    @Test fun writtenLessonOffline() { val run = run(Lang.FR, "fr-1-1", FakeTutor(ready = false), "offline"); assertNull(run.mark); assertNotNull(run.score) }
    @Test fun spokenLesson() {
        grant()
        val tutor = FakeTutor().apply { deaf = 1 }
        val run = run(Lang.RU, "ru-1-0", tutor, "spoken")
        assertEquals("a recording without words isn't marked", listOf("listen 7", "listen 7"), tutor.asked)
        assertEquals("Извините, это мой место.", run.mine); assertEquals(64, run.mark!!.score)
        assertTrue("моё место" in app.store[Lang.RU].hard)
    }
    @Test fun spokenLessonOffline() { val run = run(Lang.RU, "ru-1-0", FakeTutor(ready = false), "spoken-offline"); assertNull(run.mark) }
    private fun grant() = org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
    @Test fun realText() {
        val run = run(Lang.FR, "fr-1-2", FakeTutor(), "real", wrong = 2)
        assertEquals(listOf("personne ne = nobody"), run.gaps)
        assertEquals("meaning of Au", run.looked["Au"]); assertTrue("au" in app.store[Lang.FR].hard)
    }
    @Test fun todayTab() = main(Tab.TODAY, "today")
    @Test fun todayDark() = main(Tab.TODAY, "today-dark", true)
    @Test fun review() = main(Tab.REVIEW, "review")
    @Test fun real() = main(Tab.REAL, "real")
    @Test fun you() = main(Tab.YOU, "you")

    private fun stage(lang: Lang) = Stage(lang, speech, true, true) { false }
    private fun chapter(lang: Lang, id: String) = app.course(lang).chapters.first { it.id == id }
    private fun drill(lang: Lang, id: String, i: Int, k: Kind) = chapter(lang, id).let { DrillMaker(app.course(lang), Random(1)).make(it, it.phrases[i], k.skill, k.tier, false) }
    private fun card(lang: Lang, name: String, dark: Boolean = false, act: () -> Unit = {}, content: @Composable () -> Unit) {
        show(lang, dark) { Box(Modifier.fillMaxSize().background(LocalPalette.current.paper)) { content() } }
        act(); shot(name)
    }

    @Test fun hook() { val c = chapter(Lang.RU, "cafe"); show(Lang.RU) { Box(Modifier.background(LocalPalette.current.hue)) { HookCard(Card.Hook(c)) {} } }; shot("hook") }
    @Test fun teach() { val c = chapter(Lang.RU, "where"); card(Lang.RU, "teach", act = { rule.onNodeWithText("What changes?").performClick() }) { TeachCard(Card.Teach(c, c.ideas[1]), stage(Lang.RU)) {} } }
    @Test fun meet() { val c = chapter(Lang.RU, "hello"); card(Lang.RU, "meet") { MeetCard(Card.Meet(c, c.phrases[0]), stage(Lang.RU)) {} } }
    @Test fun talk() { val c = chapter(Lang.FR, "past"); card(Lang.FR, "talk", act = { rule.onNodeWithText("It rained").performScrollTo().performClick(); rule.onNodeWithText("Show English").performScrollTo().performClick() }) { TalkCard(Card.Talk(c, c.questions[0], true, listOf("The sea was far", "It rained", "They arrived late")), stage(Lang.FR), {}) {} } }
    @Test fun build() = card(Lang.FR, "build", act = { rule.onNodeWithText("Je").performClick() }) { DrillCard(drill(Lang.FR, "some", 0, Kind.BUILD), stage(Lang.FR)) {} }

    @Test fun typeFrench() = card(Lang.FR, "type-fr", dark = true) { DrillCard(drill(Lang.FR, "work", 2, Kind.WRITE_ALL), stage(Lang.FR)) {} }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f)
    fun smallPhoneLargeText() = card(Lang.FR, "small", act = { rule.onNodeWithText("Check").assertIsDisplayed(); rule.onNodeWithText("space").assertIsDisplayed() }) {
        DrillCard(drill(Lang.FR, "argue", 3, Kind.WRITE_ALL), stage(Lang.FR)) {}
    }

    @Test fun typeRussian() {
        var got: Boolean? = null
        card(Lang.RU, "type-ru", act = {
            "вода".forEach { rule.onNodeWithText(it.toString()).performClick() } // right word, wrong case
            shot("type-ru-before")
            rule.onNodeWithText("Check").performClick()
        }) { DrillCard(drill(Lang.RU, "cafe", 1, Kind.GAP_TYPE), stage(Lang.RU)) { got = it } }
        rule.onNodeWithText("Continue").performClick()
        assertEquals(false, got)
    }

    @Test fun speaking() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        var got: Boolean? = null
        speech.next = Hearing.Words(listOf("я хочу сок"))
        card(Lang.RU, "speak", act = { rule.onNodeWithContentDescription("Speak").performClick() }) { DrillCard(drill(Lang.RU, "cafe", 3, Kind.SAY), stage(Lang.RU)) { got = it } }
        speech.next = Hearing.Words(listOf("я хочу чай с лимоном"))
        rule.onNodeWithContentDescription("Speak").performClick()
        rule.onNodeWithText("Continue").performClick()
        assertEquals(true, got)
    }

    @Test fun placement() {
        seeded()
        var done = false
        show(Lang.RU) { PlacementScreen(app.store, app.course(Lang.RU), speech, { done = true }, {}) }
        shot("placement")
        rule.onNodeWithText("I know some. Test me").performClick()
        repeat(12) { if (rule.onAllNodesWithText("I don't know").fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText("I don't know").performClick() }
        rule.onNodeWithText("Start at A1").assertExists()
        shot("placement-result")
        rule.onNodeWithText("Start the first lesson").performClick()
        assertTrue(done)
    }

    /** Answers every card correctly, by whatever means it offers, until the lesson ends. */
    private fun play(lang: Lang, name: String = lang.code, setUp: LangState.() -> Unit = {}) {
        speech.hears = false
        val s = seeded()[lang].apply(setUp)
        val session = Session(Planner(app.course(lang), Random(7)).plan(s, today()), app.course(lang), 1f, Random(7))
        var finished by mutableStateOf(false)
        show(lang) { if (finished) DoneScreen(app.store, session) {} else LessonScreen(app.store, app.course(lang), speech, session, { finished = true }, {}) }
        fun tap(text: String) = rule.onAllNodes(hasText(text) and hasClickAction()).onFirst().let { n -> runCatching { n.performScrollTo() }; n.performClick() }
        var guard = 0
        while (!session.done && guard++ < 60) {
            when (val c = session.card!!) {
                is Card.Hook -> tap("Show me")
                is Card.Teach -> { repeat(c.idea.steps.size - 1) { tap("What changes?") }; tap("Got it") }
                is Card.Meet -> tap("Next")
                is Card.Open -> {
                    if (c.task.skill == Skill.WRITE) { "oui".forEach { tap(it.toString()) }; shot("open"); tap("Compare") } else tap("I've said it. Let me compare")
                    shot("open-${c.task.skill}"); tap("Mine works too")
                }
                is Card.Talk -> { tap(c.question.answer); tap("Continue") }
                is Card.Drill -> {
                    when (c.kind) {
                        Kind.BUILD -> { c.phrase.text.tiles().forEach { w -> rule.onAllNodes(hasText(w) and hasClickAction()).onLast().performClick() }; tap("Check") }
                        Kind.GAP_TYPE, Kind.DICTATE, Kind.WRITE_ALL -> {
                            c.answer.spoken().lowercase().filter { it.isLetter() || it in " '-" }.forEach { ch -> if (ch == ' ') tap("space") else rule.onNode(hasText(ch.toString()) and hasClickAction()).performClick() }
                            tap("Check")
                        }
                        Kind.SHADOW, Kind.SAY -> { tap("I've said it. Let me compare"); tap("Sounded right") }
                        else -> tap(c.answer)
                    }
                    tap("Continue")
                }
            }
            rule.waitForIdle()
        }
        assertTrue("stuck on ${session.card}", session.done)
        assertTrue(session.results.all { it.second })
        assertEquals(4, session.results.map { it.first }.toSet().size)
        assertTrue(today() in s.days)
        assertEquals(session.lesson.finishesChapter, session.lesson.chapter!!.id in s.done)
        shot("done-$name")
        // And it is all still there after a restart.
        val again = Store(File(app.filesDir, "progress.json"))[lang]
        assertEquals(s.done, again.done); assertEquals(s.mem.keys, again.mem.keys); assertEquals(s.days, again.days)
    }
    @Test fun wholeLessonFrench() = play(Lang.FR)
    @Test fun wholeLessonRussian() = play(Lang.RU)
    @Test fun wholeLessonC1() = play(Lang.FR, "c1") { ability.fill(4f) }
    @Test fun wholeLessonC1SecondHalf() = play(Lang.FR, "c1b") { ability.fill(4f); half = "irony" }
    @Test fun wholeLessonHome() = play(Lang.RU, "home") { heritage = true; floatArrayOf(1f, 3.2f, 3.2f, 1f).copyInto(ability) }
    @Test fun pickSpelling() = card(Lang.RU, "home-pick") { DrillCard(drill(Lang.RU, "home-tsya", 1, Kind.GAP_PICK), stage(Lang.RU)) {} }

    @Test fun heritagePlacement() {
        val st = seeded()
        show(Lang.RU) { PlacementScreen(app.store, app.course(Lang.RU), speech, {}, {}) }
        rule.onNodeWithText("I grew up speaking it").performClick()
        shot("heritage")
        rule.onNodeWithText("Test me").performClick()
        repeat(12) { if (rule.onAllNodesWithText("I don't know").fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText("I don't know").performClick() }
        rule.onNodeWithText("Grammar: A1").assertExists()
        rule.onNodeWithText("Start the first lesson").performClick()
        assertTrue(st[Lang.RU].heritage && st[Lang.RU].ability[Skill.SPEAK.ordinal] > 3f)
        assertTrue(Store(File(app.filesDir, "progress.json"))[Lang.RU].heritage)
    }

    @Test fun account() {
        seeded()
        var account by mutableStateOf(Account(available = true))
        show { MainScreen(app.store, app.courses, speech, FakeTutor(), true, Tab.YOU, {}, {}, { _, _ -> }, {}, {}, {}, account) }
        rule.onNodeWithText("Sign in with Google").assertExists()
        shot("account-out")
        account = Account(available = true, name = "you@example.com")
        shot("account-in")
        rule.onNodeWithContentDescription("What do you like? Separate with commas").performScrollTo().performTextReplacement("sailing")
        rule.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("sailing", app.store.interests)
    }

    @Test fun mistakesAreKept() {
        val s = seeded()[Lang.FR]
        val course = app.course(Lang.FR)
        val c = chapter(Lang.FR, "cafe")
        val card = DrillMaker(course, Random(1)).make(c, c.phrases[0], Skill.READ, 1, false)
        val session = Session(Lesson(Lang.FR, c, true, listOf(card)), course, 1f, Random(1))
        show { LessonScreen(app.store, course, speech, session, {}, {}) }
        val wrong = card.options.first { it != card.answer }
        rule.onNodeWithText(wrong).performClick()
        rule.onNodeWithText("Continue").performClick()
        rule.waitForIdle()
        assertEquals(listOf(Miss("cafe:0", Skill.READ, card.phrase.text, card.answer, wrong)), s.misses)
    }

    @Test fun reminders() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val st = seeded()
        Reminders.scheduleAll(app)
        assertEquals(2, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
        fun fire(l: Lang) = ReminderReceiver().onReceive(app, Intent("app.cinqpyat.REMIND").putExtra(EXTRA_LANG, l.code))
        fire(Lang.RU); assertEquals(1, shown.size())
        st.edit { st[Lang.FR].days += today() }
        fire(Lang.FR); assertEquals("no nagging after the lesson is done", 1, shown.size())
        st.edit { st[Lang.RU].on = false }
        Reminders.scheduleAll(app)
        assertEquals(1, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }

    @Test fun activityStarts() {
        seeded()
        org.robolectric.Robolectric.buildActivity(MainActivity::class.java, Intent().putExtra(EXTRA_LANG, "ru")).setup().use { }
    }
}
