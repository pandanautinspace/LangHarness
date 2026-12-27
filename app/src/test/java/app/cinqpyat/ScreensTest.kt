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
        show(dark = dark) { MainScreen(app.store, app.courses, speech, true, tab, {}, { _, _ -> }, {}, {}) }
        shot(name)
    }
    @Test fun todayTab() = main(Tab.TODAY, "today")
    @Test fun todayDark() = main(Tab.TODAY, "today-dark", true)
    @Test fun chapters() = main(Tab.CHAPTERS, "chapters")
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
        val st = seeded()
        st.edit { st[Lang.FR].note = "You often use the infinitive where the past is needed, as in “j'ai manger”."; interests = "cooking" }
        var account by mutableStateOf(Account(available = true))
        show { MainScreen(app.store, app.courses, speech, true, Tab.YOU, {}, { _, _ -> }, {}, {}, account) }
        rule.onNodeWithText("Sign in with Google").assertExists()
        shot("account-out")
        account = Account(available = true, name = "you@example.com")
        shot("account-in")
        rule.onNodeWithContentDescription("What do you like? Chapters will be set there").performTextReplacement("sailing")
        rule.onNodeWithText("Save").performClick()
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
