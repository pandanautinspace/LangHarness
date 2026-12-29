package app.cinqpyat

import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

object Samples {
    val french = """
    {"title": "Le mauvais café", "title_en": "The wrong café", "can_do": "After this you can explain a mix-up.", "picture": "cup",
     "setup": "Clara is waiting for Thomas near the station.",
     "piece": [
      {"who": "", "text": "Clara attend Thomas depuis vingt minutes.", "en": "Clara has been waiting for Thomas for twenty minutes."},
      {"who": "Clara", "text": "Franchement, il exagère.", "en": "Honestly, he's pushing it."},
      {"who": "", "text": "Elle relit son dernier message.", "en": "She rereads his last message."},
      {"who": "Clara", "text": "Oh non, j'avais mal lu !", "en": "Oh no, I had misread!"},
      {"who": "", "text": "Thomas avait écrit : en face de la gare.", "en": "Thomas had written: opposite the station."}],
     "question": {"q": "Why does Clara stop being angry?", "right": "The mistake was hers", "wrong": ["Thomas arrives", "Thomas says sorry"]},
     "pattern": {"name": "What had happened before", "explain": "Use avais or avait plus the past participle.", "from_piece": ["j'avais mal lu", "Thomas avait écrit"], "trap": ""},
     "phrases": [{"text": "en face de la gare", "en": "opposite the station"}, {"text": "il exagère", "en": "he's pushing it"}],
     "exercises": [
      {"type": "choose", "prompt": "Clara ___ mal lu le message avant d'arriver.", "options": ["avait", "aurait", "aura"], "answer": "avait", "why": "It happened earlier.", "hint": "Before the past.", "tests": {"kind": "grammar", "text": "avait lu", "en": "had read"}},
      {"type": "fill", "prompt": "Thomas ___ un message. (Thomas had written a message.)", "answer": "avait écrit", "why": "", "hint": "Two words.", "tests": {"kind": "grammar", "text": "avait écrit", "en": "had written"}},
      {"type": "build", "prompt": "I had misread his message.", "answer": "J'avais mal lu son message.", "why": "", "hint": "Start with the person."},
      {"type": "hear", "prompt": "She rereads the message.", "answer": "Elle relit le message.", "why": "", "hint": ""},
      {"type": "say", "prompt": "He is opposite the station.", "answer": "Il est en face de la gare.", "why": "", "hint": ""}],
     "comeback": [],
     "finish": {"mode": "write", "task": "You went to the wrong cinema. Write to your friend.", "must": ["Say sorry", "Say what you had misunderstood"], "hints": ["What went wrong first?", "What had happened before", "Désolé, j'avais"], "model": "Désolé, j'avais mal compris l'adresse.", "model_en": "Sorry, I had misunderstood the address."},
     "plan": "Practise avais and avait."}""".trimIndent()

    val russian = """
    {"title": "Где моё место?", "title_en": "Where is my seat?", "can_do": "After this you can say what is yours.", "picture": "train",
     "setup": "Someone is in your seat on the train.",
     "piece": [
      {"who": "Анна", "text": "Извините, это моё место.", "en": "Excuse me, this is my seat."},
      {"who": "Борис", "text": "Ваше место? У меня билет.", "en": "Your seat? I have a ticket."},
      {"who": "Анна", "text": "А какой у вас вагон?", "en": "And which carriage are you in?"},
      {"who": "Борис", "text": "Ой, мой вагон рядом.", "en": "Oh, my carriage is next door."},
      {"who": "Анна", "text": "Ничего, хорошей дороги!", "en": "No problem, have a good trip!"}],
     "question": {"q": "Who made the mistake?", "right": "Boris", "wrong": ["Anna", "The conductor"]},
     "pattern": {"name": "My with each gender", "explain": "мой for masculine, моё for neuter.", "from_piece": ["моё место", "мой вагон"], "trap": ""},
     "phrases": [{"text": "Извините", "en": "Excuse me"}, {"text": "хорошей дороги", "en": "have a good trip"}],
     "exercises": [
      {"type": "choose", "prompt": "Это ___ билет.", "options": ["мой", "моя", "моё"], "answer": "мой", "tests": {"kind": "grammar", "text": "мой билет", "en": "my ticket"}},
      {"type": "fill", "prompt": "Это ___ место. (This is my seat.)", "answer": "моё", "tests": {"kind": "grammar", "text": "моё место", "en": "my seat"}},
      {"type": "say", "prompt": "Excuse me, this is my seat.", "answer": "Извините, это моё место."}],
     "comeback": [{"item": 0, "exercise": {"type": "fill", "prompt": "Где ___? (Where is the carriage?)", "answer": "вагон"}}, {"item": 0, "exercise": {"type": "fill", "prompt": "no gap here", "answer": "вагон"}}],
     "finish": {"mode": "speak", "task": "Someone took your umbrella.", "must": ["Say it is yours"], "hints": ["Whose is it?", "My with each gender"], "model": "Извините, это мой зонт.", "model_en": "Excuse me, this is my umbrella."},
     "plan": "Genders."}""".trimIndent()

    val article = Article(
        Lang.FR, "Le phare", "Une autrice", "Global Voices", "CC BY 3.0", "https://example.org/phare",
        listOf("Au bout de l’île, un vieux phare veille encore sur les bateaux. Personne n’y habite depuis longtemps.", "Les habitants veulent le réparer, faute de quoi il risque de s’effondrer cet hiver."),
    )
    val help = """
    {"before": "A village and its lighthouse.",
     "glossary": [{"text": "phare", "en": "lighthouse"}, {"text": "faute de quoi", "en": "failing which"}, {"text": "not in it", "en": "x"}],
     "questions": [
      {"q": "Who lives there?", "answer": "Nobody", "wrong": ["A keeper", "Sailors"], "evidence": "Personne n'y habite", "tests": "personne ne = nobody"},
      {"q": "What if it isn't repaired?", "answer": "It may collapse", "wrong": ["It will be sold", "It will be painted"], "evidence": "il risque de s'effondrer cet hiver", "tests": "risquer de"},
      {"q": "Invented?", "answer": "a", "wrong": ["b", "c"], "evidence": "never said", "tests": ""}],
     "second_pass": [
      {"quote": "Personne n'y habite depuis longtemps.", "plain": "Nobody has lived there for a long time.", "how": "personne + ne", "practise": "Personne n'y va.", "practise_en": "Nobody goes there."},
      {"quote": "faute de quoi il risque de s'effondrer", "plain": "otherwise it may collapse", "how": "faute de quoi", "practise": "", "practise_en": ""}]}""".trimIndent()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WrittenTest {
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private fun course(l: Lang) = app.course(l)
    private fun rejected(json: String, lang: Lang): List<String> =
        try { Writer.check(json, lang, if (lang == Lang.RU) app.words else null); emptyList() } catch (e: Rejected) { e.problems }

    // ---- Checking what the AI wrote

    @Test fun `good lessons pass, with stress from the dictionary`() {
        val fr = Written.parse(Writer.check(Samples.french, Lang.FR, null))
        assertEquals(5, fr.exercises.size); assertEquals(Skill.WRITE, fr.finish.skill)
        val o = Writer.check(Samples.russian, Lang.RU, app.words)
        val ru = Written.parse(o)
        assertEquals("Извини${STRESS}те, э${STRESS}то моё ме${STRESS}сто.", ru.piece[0].text)
        assertEquals("the exercise without a gap is dropped", 1, o.getJSONArray("comeback").length())
        // English and the answer key are untouched by marking.
        assertTrue(ru.exercises.first { it.way == Way.CHOOSE }.let { it.answer in it.options })
        assertEquals("After this you can say what is yours.", ru.canDo)
    }

    @Test fun `bad lessons are refused with a reason`() {
        fun fr(a: String, b: String) = Samples.french.also { assertTrue(a in it) }.replace(a, b)
        assertTrue(rejected("Sorry, no.", Lang.FR).any { "JSON" in it })
        assertTrue(rejected(fr("\"j'avais mal lu\"", "\"j'avais tout lu\""), Lang.FR).any { "exact quotation" in it })
        assertTrue(rejected(fr("\"answer\": \"avait\"", "\"answer\": \"avais\""), Lang.FR).any { "one of the options" in it })
        assertTrue(rejected(fr("Thomas ___ un message.", "Thomas un message."), Lang.FR).any { "___" in it })
        assertTrue(rejected(fr("\"Thomas arrives\"", "\"The mistake was hers\""), Lang.FR).any { "wrong answers" in it })
        val ru = Samples.russian
        assertTrue(rejected(ru.replace("вагон рядом", "сосисед рядом"), Lang.RU).any { "сосисед" in it })
        assertTrue(rejected(ru.replace("какой у вас вагон", "какой у вас ваrон"), Lang.RU).any { "mixes Latin" in it })
    }

    @Test fun `a rare word is accepted if the AI stands by it`() {
        val t = Samples.russian.replace("вагон рядом", "вагончикус рядом").replace("\"мой вагон\"", "\"мой\"")
        val first = assertThrows(Rejected::class.java) { Writer.check(t, Lang.RU, app.words) }
        assertEquals(1, first.problems.size); assertEquals(t, first.draft)
        Writer.check(t, Lang.RU, app.words, first)
        assertThrows(Rejected::class.java) { Writer.check(t.replace("Ничего", "Ой, чокинг"), Lang.RU, app.words, first) }
    }

    @Test fun `the word list knows its stress and its limits`() {
        val w = app.words
        assertEquals("приве'т", w.find("Привет")); assertEquals("доезжа'йте", w.find("доезжайте"))
        assertEquals("two meanings, two stresses", "замок", w.find("замок"))
        assertNull(w.find("чокинг"))
        assertEquals(listOf("чокинг"), w.unknown("Анна потеряна, а чокинг активирована дома."))
        assertEquals(listOf("ёлка", "а", "я'щик"), listOf("ёлка", "а", "ящик").map(w::find))
        // Everything the built-in course teaches is known to it.
        val taught = course(Lang.RU).chapters.filter { !it.home }.flatMap { c -> c.phrases.map { it.text } + c.talk.map { it.text } }
        assertEquals(emptyList<String>(), taught.flatMap(w::unknown).distinct())
    }

    @Test fun `only true quotations survive in a real text`() {
        val o = Real.check(Samples.help, Samples.article)
        val r = Reading.parse(o)
        assertEquals(Samples.article, r.article)
        assertEquals(listOf("phare", "faute de quoi"), r.glossary.map { it.text })
        assertEquals(2, r.asks.size); assertEquals(2, r.again.size)
        assertThrows(Rejected::class.java) { Real.check(Samples.help.replace("Personne n'y", "Quelqu'un y"), Samples.article) }
    }

    @Test fun `articles lose their captions and notes, not their text`() {
        val body = "Une phrase assez longue pour compter comme un vrai paragraphe de l&#8217;article&nbsp;publié."
        val feed = "<rss><item><title>Un &amp; deux</title><link>https://x.org/1</link><dc:creator><![CDATA[Zoé]]></dc:creator><content:encoded><![CDATA[" +
            "<p><big class='tagline'><em>Un chapeau assez long pour passer la limite de soixante signes, donc à retirer.</em></big></p>" +
            "<div class=\"wp-caption aligncenter\"><img src='a'/><p class=\"wp-caption-text\">Une légende assez longue pour passer la limite, elle aussi à retirer ici.</p></div>" +
            "<p>$body</p><p><em>Une note de la rédaction, tout en italique, et assez longue pour passer la limite.</em></p><p>$body</p>]]></content:encoded></item></rss>"
        val a = Real.voices(Lang.FR, feed).single()
        assertEquals("Un & deux", a.title); assertEquals("Zoé", a.by)
        assertEquals(List(2) { "Une phrase assez longue pour compter comme un vrai paragraphe de l’article publié." }, a.paragraphs)
        assertEquals(1, a.opening(5).paragraphs.size)
    }

    // ---- Planning

    private fun learner() = LangState().apply { on = true; placed = true; ability.fill(1.5f); know.fill(1.5f) }
    private fun entry(id: String, form: String = "story", vararg skills: Skill = arrayOf(Skill.READ, Skill.WRITE), focus: String? = null) = Entry(id, id, id, Level.B1, form, focus, skills.toList())

    @Test fun `neglected skills come back`() {
        val s = learner()
        s.used[100] = intArrayOf(9, 0, 0, 9)
        Path.brief(s, course(Lang.FR), 100).let { assertEquals(Skill.LISTEN, it.input); assertEquals(Skill.SPEAK, it.output) }
        s.used[100] = intArrayOf(0, 9, 9, 0)
        Path.brief(s, course(Lang.FR), 100).let { assertEquals(Skill.READ, it.input); assertEquals(Skill.WRITE, it.output) }
        assertEquals(Skill.READ, Path.brief(s.also { it.used[100] = intArrayOf(9, 0, 0, 9) }, course(Lang.FR), 100, canListen = false).input)
    }

    @Test fun `the checklist moves on only when a lesson went well`() {
        val s = learner()
        val first = Path.brief(s, course(Lang.FR), 100).focus!!
        assertEquals(s.level, first.level)
        val e = entry("fr-1-0", focus = first.id).also { s.written[it.id] = it }
        assertNotEquals("not taught twice while one is waiting", first.id, Path.brief(s, course(Lang.FR), 100).focus!!.id)
        fun finish(score: Int) = Run(Lang.FR, e, e.level, steps = emptyList()).also { it.mark = Mark(score, 0, 0, 0, "", emptyList(), ""); s.complete(it, 100) }
        finish(40)
        assertEquals(first.id, Path.brief(s, course(Lang.FR), 100).focus!!.id)
        finish(80)
        assertTrue(first.id in s.done); assertEquals(80, e.score)
    }

    @Test fun `real texts wait for A2, then come more often`() {
        fun share(level: Float) = learner().let { s ->
            s.ability.fill(level)
            repeat(60) { n -> (if (Path.wantsReal(s)) Path.REAL else "story").let { f -> s.written["$n"] = entry("$n", f) } }
            s.written.values.count { it.form == Path.REAL }
        }
        assertEquals(0, share(0.2f)); assertEquals(10, share(1.2f)); assertEquals(15, share(2.2f)); assertEquals(20, share(3.2f))
    }

    @Test fun `only what was hard is reviewed, in a new sentence, until it sticks`() {
        val s = learner()
        val e = Written.parse(JSONObject(Samples.french)).exercises[1]
        s.practised(e, null, right = true, shaky = false, got = "", Level.B1, 100)
        assertTrue(s.hard.isEmpty())
        s.practised(e, null, right = true, shaky = true, got = "", Level.B1, 100) // needed a hint
        val h = s.hard.values.single()
        assertEquals(emptyList<Hard>(), s.hardest(100)); assertEquals(listOf(h), s.hardest(101))
        h.turns += e.copy(prompt = "Elle ___ une lettre.")
        assertEquals("Elle ___ une lettre.", h.next.prompt)
        var day = 101L
        var times = 0
        while (h.strength < Hard.LASTING) { day = h.due; s.practised(h.next, h, true, false, "", Level.B1, day); times++ }
        assertEquals(5, times)
        s.practised(h.next, h, false, false, "a écrit", Level.B1, h.due)
        assertTrue(h.strength < 21); assertEquals("a écrit", s.misses.last().got)
    }

    @Test fun `review takes at most a fifth of a lesson`() {
        val s = learner()
        val w = Written.parse(JSONObject(Samples.french))
        repeat(30) { n -> val p = Point(Sort.WORD, "mot$n", "word $n"); s.hard[p.key] = Hard(p, Exercise.recall(p, Lang.FR)) }
        val run = Run.lesson(entry("fr-1-0"), w, s, 100)
        val warm = run.steps.takeWhile { it is Step.Practice }.size
        assertTrue("$warm of ${run.steps.size}", warm >= 1 && warm * 5 <= run.steps.size)
        assertEquals(10, Run.review(Lang.FR, s, 100).steps.size)
    }

    @Test fun `extra exercises reach the items they review`() {
        val st = store("s.json")
        val s = st[Lang.RU].apply { on = true; placed = true }
        val p = Point(Sort.WORD, "вагон", "carriage")
        val h = Hard(p, Exercise.recall(p, Lang.RU)).also { s.hard[p.key] = it }
        val brief = Path.brief(s, course(Lang.RU), 100)
        assertEquals(listOf(h), brief.back)
        assertTrue("0. вагон (carriage)" in Writer.prompt(brief, s, "", ""))
        st.shelve(Lang.RU, brief, Writer.check(Samples.russian, Lang.RU, app.words), "ru-100-0")
        assertEquals(p, h.turns.single().point); assertEquals("Genders.", s.plan)
        assertEquals("ru-100-0", s.waiting.single().id)
        assertNotNull(st.content("ru-100-0"))
    }

    @Test fun `the learner's instructions are sent, and said to win`() {
        val s = learner().apply { missed(Miss("", Skill.WRITE, "", "avait lu", "a lu")); plan = "Drill the past." }
        val t = Writer.prompt(Path.brief(s, course(Lang.FR), 100), s, "climbing", "No business topics.", Rejected(listOf("fix this"), "MY DRAFT"))
        listOf("climbing", "No business topics.", "These win over your plan", "Drill the past.", "they answered \"a lu\"", "fix this", "MY DRAFT").forEach { assertTrue(it, it in t) }
        assertFalse("OWN INSTRUCTIONS" in Writer.prompt(Path.brief(s, course(Lang.FR), 100), s, "", ""))
    }

    @Test fun `an honest mark moves the levels and leaves its mistakes for review`() {
        val m = Coach.read("""{"score": 35, "scores": {"task": 60, "grammar": 20, "vocabulary": 40}, "good": "", "fixes": [{"wrong": "j'ai avais", "right": "j'avais", "why": "one verb", "kind": "grammar"}], "natural": "J'avais."}""")
        val s = learner()
        s.marked(m, Skill.WRITE, Lang.FR, Level.A2, 100)
        assertTrue(s.ability[Skill.WRITE.ordinal] < 1.5f && s.know[0] < s.know[1] && s.know[1] < 1.5f)
        assertEquals(1.5f, s.ability[Skill.READ.ordinal])
        assertEquals("j'avais", s.hard.values.single().next.answer)
    }

    @Test fun `a recording is marked on what was heard`() {
        val m = Coach.read("""{"heard": "это мой место", "score": 140, "scores": {"task": 80, "pronunciation": 40}, "fixes": [], "sounds": [{"word": "место", "note": "too long"}, {"word": "x", "note": ""}], "tip": "", "natural": ""}""")
        assertEquals(100, m.score); assertEquals(40, m.voice!!.pronunciation); assertEquals(100, m.voice.fluency); assertEquals(1, m.voice.sounds.size)
        assertNull(Coach.read("""{"score": 50}""").voice)
        val wav = Wav.of(ByteArray(32_000))
        assertEquals("RIFF", String(wav, 0, 4)); assertEquals(32_044, wav.size); assertEquals(1, Take(wav, false).seconds)
        assertTrue("never change a score" in Coach.wishes("Be gentle")); assertEquals("", Coach.wishes(""))
    }

    @Test fun `reminders favour what has worked, and only say true things`() {
        val st = store("n.json")
        st.nudges[Nudge.STREAK] = intArrayOf(10, 9); st.nudges[Nudge.STORY] = intArrayOf(10, 1); st.nudges[Nudge.PROGRESS] = intArrayOf(10, 1)
        val picked = (1..400).map { st.nudge(Nudge.entries, Random(it)) }.groupingBy { it }.eachCount()
        assertTrue(picked.getValue(Nudge.STREAK) > 280); assertEquals(3, picked.size)
        assertTrue(Nudge.entries.all { Reminders.nudge(it, Lang.FR, LangState(), 100) == null })
        val s = learner().apply { days += listOf(98L, 99L) }
        assertEquals("2 days of French in a row", Reminders.nudge(Nudge.STREAK, Lang.FR, s, 100)!!.first)
    }

    // ---- Backing up

    private fun store(name: String) = Store(File(app.filesDir, name).apply { delete() })

    private fun studied() = store("a.json").also { st ->
        st.welcome()
        st.put("ru-20000-0", Writer.check(Samples.russian, Lang.RU, app.words))
        st.put("ru-20000-1", Writer.check(Samples.russian, Lang.RU, app.words))
        st.put("ru-20000-2", Real.check(Samples.help, Samples.article))
        st.edit {
            interests = "climbing, tea"; wishes = "More stories."; goal = 20
            st[Lang.RU].apply {
                on = true; placed = true; heritage = true; ability.fill(1.5f); know.fill(2.5f); plan = "Mind the endings."; done += listOf("hello", "home-tsya")
                written["ru-20000-0"] = Entry("ru-20000-0", "Где?", "Where?", Level.A2, "story", "hello", listOf(Skill.LISTEN, Skill.SPEAK), done = 20000, score = 71, mine = "мой зонт")
                written["ru-20000-1"] = Entry("ru-20000-1", "Где?", "Where?", Level.A2, "topic", null, listOf(Skill.READ, Skill.WRITE))
                written["ru-20000-2"] = Entry("ru-20000-2", "Le phare", "", Level.A2, Path.REAL, null, listOf(Skill.READ))
                listOf("hello:0", "home-tsya:1").forEach { id -> record(id, Skill.WRITE, 2, Level.A1, true, 20000); record(id, Skill.WRITE, 2, Level.A1, true, mem.getValue(id).due) }
                val p = Point(Sort.GRAMMAR, "мой биле${STRESS}т", "my ticket")
                struggled(p, Exercise(Way.FILL, "Это ___ билет.", "мой", point = p), 20000)
                lessons = 2; days += listOf(20000L, 20001L); scores[20000] = intArrayOf(20, 45); scores[20001] = intArrayOf(9, 10); used[20001] = intArrayOf(1, 2, 3, 4); seconds[20001] = 300
            }
        }
    }

    private fun save(st: Store): List<Map<String, Doc>> {
        val s = st[Lang.RU]
        return listOf(Records.cards(Lang.RU, s, course(Lang.RU)), Records.lessons(Lang.RU, s, course(Lang.RU), 20001, st::content), Records.days(Lang.RU, s))
    }

    @Test fun `a new phone gets everything back, except the publishers' texts`() {
        val a = studied()
        val (cards, lessons, days) = save(a)
        assertFalse(lessons.values.any { "phare" in it.toString() })
        val profile = Records.profile(a, null, 20001)
        val b = store("b.json")
        b.edit { Records.restore(this, profile, cards.values, lessons.values, days.values) }
        val x = a[Lang.RU]
        val y = b[Lang.RU]
        assertTrue(y.on && y.placed && y.heritage)
        assertEquals(x.done, y.done); assertEquals(x.days, y.days); assertEquals(x.plan, y.plan); assertEquals(2, y.lessons)
        assertArrayEquals(x.ability, y.ability, 0.01f); assertArrayEquals(x.know, y.know, 0.01f)
        assertEquals(x.mem.mapValues { it.value.due }, y.mem.mapValues { it.value.due })
        assertEquals(setOf("ru-20000-0", "ru-20000-1"), y.written.keys)
        y.written.getValue("ru-20000-0").let { assertEquals(71, it.score); assertEquals("мой зонт", it.mine); assertEquals(20000L, it.done); assertEquals(listOf(Skill.LISTEN, Skill.SPEAK), it.skills); assertEquals("hello", it.focus) }
        assertEquals(1, y.waiting.size)
        assertEquals(a.content("ru-20000-1").toString(), b.content("ru-20000-1").toString())
        val (h, k) = x.hard.values.single() to y.hard.values.single()
        assertEquals(h.point, k.point); assertEquals(h.due, k.due); assertEquals(h.next, k.next)
        assertEquals("climbing, tea", b.interests); assertEquals("More stories.", b.wishes); assertEquals(20, b.goal)
        assertFalse(b[Lang.FR].on)
        // And there is nothing left to send.
        val nothing = emptyMap<String, Doc>() to emptyMap<String, Doc>()
        val again = save(b)
        assertEquals(nothing, Records.changes(cards, again[0], Records.CARD_CHANGES))
        assertEquals(nothing, Records.changes(lessons, again[1], Records.LESSON_CHANGES))
        assertEquals(nothing, Records.changes(days, again[2], emptySet()))
        System.getenv("RECORDS_OUT")?.let { File(it).writeText(JSONObject(mapOf("profile" to profile, "cards" to cards, "lessons" to lessons, "days" to days)).toString()) }
    }

    @Test fun `levels set in Slovo and Mot are used, and not overwritten`() {
        fun levels(vararg n: Long) = listOf("reading", "listening", "speaking", "writing", "grammar", "vocabulary").zip(n.toList()).toMap()
        val had = mapOf("russianLevels" to levels(330, 310, 220, 120, 150, 260), "frenchLevels" to levels(30, 30, 30, 30, 30, 30), "dailyGoalMinutes" to 15L, "aiPromptDirectives" to "Mixes up cases.")
        fun signIn(st: Store) = st.edit { Records.restore(this, had, emptyList(), emptyList(), emptyList()); owner = "me" }

        val new = store("c.json").also(::signIn)
        assertTrue(new[Lang.RU].on && new[Lang.RU].placed)
        assertArrayEquals(floatArrayOf(3.3f, 3.1f, 2.2f, 1.2f), new[Lang.RU].ability, 0.001f)
        assertArrayEquals(floatArrayOf(1.5f, 2.6f), new[Lang.RU].know, 0.001f)
        assertEquals(15, new.goal); assertEquals("Mixes up cases.", new[Lang.RU].plan); assertEquals("", new.wishes)
        assertFalse(new[Lang.FR].placed)
        val saved = Records.profile(new, had, 20001)
        assertEquals(had["russianLevels"], saved["russianLevels"]); assertFalse("frenchLevels" in saved || "aiPromptDirectives" in saved)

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
        val h = a[Lang.RU].hard.values.single().also { it.answer(false, 20050) }
        val due = a[Lang.RU].mem.getValue("hello:0").due to h.due
        a.edit { Records.restore(this, null, cards.values, emptyList(), emptyList()) }
        assertEquals(due, a[Lang.RU].mem.getValue("hello:0").due to h.due)
        val (new, changed) = Records.changes(cards, save(a)[0], Records.CARD_CHANGES)
        assertTrue(new.isEmpty()); assertEquals(2, changed.size); assertTrue("cinq_ru_hello_0" in changed)
    }

    @Test fun `everything survives a restart`() {
        val a = studied()
        a.edit { nudges[Nudge.STORY] = intArrayOf(3, 1); a[Lang.RU].missed(Miss("x", Skill.READ, "a", "b", "c")) }
        val b = Store(File(app.filesDir, "a.json"))
        val (x, y) = a[Lang.RU] to b[Lang.RU]
        assertEquals(x.misses, y.misses); assertEquals(x.plan, y.plan); assertEquals("More stories.", b.wishes); assertEquals(20, b.goal)
        assertArrayEquals(x.know, y.know, 0.001f); assertArrayEquals(x.used[20001], y.used[20001]); assertEquals(x.seconds, y.seconds)
        assertArrayEquals(intArrayOf(3, 1), b.nudges[Nudge.STORY])
        assertEquals(x.written.keys.toList(), y.written.keys.toList()); assertEquals(71, y.written.getValue("ru-20000-0").score); assertNull(y.written.getValue("ru-20000-1").done)
        assertEquals(x.hard.values.single().next, y.hard.values.single().next)
    }
}
