package app.cinqpyat

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// ---------------------------------------------------------------- Learner

/** Memory of one phrase: how many days it lasts, when it is due, and how often each skill has succeeded on it. */
class Mem(var strength: Float = 1f, var due: Long = 0, val tally: IntArray = IntArray(4)) {
    fun answer(skill: Skill, right: Boolean, tier: Int, today: Long) {
        val i = skill.ordinal
        if (right) {
            tally[i]++
            // Extra practice before the phrase is due shows little about long-term memory, so it doesn't stretch the gap.
            if (today >= due) strength = min(180f, strength * (1.7f + 0.3f * tier))
        } else {
            tally[i] = maxOf(0, tally[i] - 1)
            strength = maxOf(1f, strength * 0.3f)
        }
        due = today + strength.roundToInt().coerceAtLeast(1)
    }

    /** The day of the latest answer. */
    val last get() = due - strength.roundToInt().coerceAtLeast(1)

    /** How late this is, relative to how long it was meant to last. */
    fun urgency(today: Long) = (today - due + 1) / strength
}

/** A mistake nobody has fixed yet: what was asked for and what came out instead. */
data class Miss(val phrase: String, val skill: Skill, val text: String, val expected: String, val got: String)

/** A lesson written for this learner, or a real text prepared for them. Its content is on the [Store]'s shelf. */
class Entry(
    val id: String, val title: String, val english: String, val level: Level, val form: String,
    /** The checklist item it teaches: the id of a built-in chapter. */
    val focus: String?, val skills: List<Skill>,
    var done: Long? = null, var score: Int? = null,
    /** What the learner wrote or said at the end. */
    var mine: String = "",
    val link: String = "",
)

/** Everything known about the learner in one language. */
class LangState {
    var on = false
    var placed = false
    var hour = 8
    var minute = 30
    /** Grew up speaking it: the ear is far ahead of the pen, so grammar sets the pace. */
    var heritage = false
    /** One number per skill: 0 is the start of A1, 1 of A2, and so on up to 4 for C1. */
    val ability = FloatArray(4)
    /** Grammar and vocabulary, on the same scale. What you know, as opposed to what you can do. */
    val know = FloatArray(2)
    val done = mutableSetOf<String>()
    /** A chapter whose first half is finished, for learners who need chapters split over two days. */
    var half: String? = null
    var lessons = 0
    /** Real seconds divided by estimated seconds. */
    var pace = 1f
    val mem = mutableMapOf<String, Mem>()
    val days = sortedSetOf<Long>()
    /** Right answers and all answers, by day. */
    val scores = mutableMapOf<Long, IntArray>()
    /** Recent mistakes, oldest first. A right answer to the same phrase in the same skill clears one. */
    val misses = mutableListOf<Miss>()
    /** The AI's own plan for this learner, from one lesson to the next. */
    var plan = ""
    /** Every lesson written so far, oldest first. */
    val written = linkedMapOf<String, Entry>()
    /** What proved hard, by [Point.key]. */
    val hard = mutableMapOf<String, Hard>()
    /** How often each skill was practised, by day. */
    val used = mutableMapOf<Long, IntArray>()
    /** Seconds of study, by day. */
    val seconds = mutableMapOf<Long, Int>()

    val overall get() = ability.average().toFloat()
    val level get() = levelOf(if (heritage) ability[Skill.WRITE.ordinal] else overall)
    fun due(today: Long) = mem.count { it.value.due <= today }
    val waiting get() = written.values.filter { it.done == null }

    /** Due for review, hardest first. */
    fun hardest(today: Long) = hard.values.filter { it.due <= today }.sortedWith(compareBy({ it.strength }, { it.due }))

    fun struggled(p: Point, e: Exercise, today: Long) {
        val known = hard[p.key]
        if (known == null) hard[p.key] = Hard(p, e, due = today + 1)
        else known.answer(false, today)
    }

    fun record(phrase: String, skill: Skill, tier: Int, level: Level, right: Boolean, today: Long) {
        // A new phrase always comes back the next day, however well its first lesson goes.
        mem.getOrPut(phrase) { Mem(due = today + 1) }.answer(skill, right, tier, today)
        if (right) misses.firstOrNull { it.phrase == phrase && it.skill == skill }?.let(misses::remove)
        used.getOrPut(today) { IntArray(4) }[skill.ordinal]++
        rate(skill, level.ordinal + (tier - 2) * 0.3f, right)
    }

    fun missed(miss: Miss) {
        misses += miss
        while (misses.size > 40) misses.removeAt(0)
    }

    fun rate(skill: Skill, difficulty: Float, right: Boolean) = move(ability, skill.ordinal, difficulty, if (right) 1f else 0f, 1f)

    /** Elo-style: surprising results move the estimate more. [score] is 0 to 1; [weight] is lower when the difficulty is only the AI's guess. */
    fun move(scale: FloatArray, i: Int, difficulty: Float, score: Float, weight: Float) {
        val expected = 1f / (1f + exp(-(scale[i] - difficulty + 0.8f) * 1.6f))
        scale[i] = (scale[i] + 0.2f * weight * (score - expected)).coerceIn(0f, 5f)
    }

    fun streak(today: Long): Int {
        var day = if (today in days) today else today - 1
        var n = 0
        while (day in days) { n++; day-- }
        return n
    }
}

fun levelOf(ability: Float) = Level.entries[(ability + 0.25f).toInt().coerceIn(0, Level.entries.lastIndex)]

// ---------------------------------------------------------------- Cards

enum class Kind(val skill: Skill, val tier: Int, val seconds: Int, val ask: String) {
    MEANING(Skill.READ, 1, 9, "What does this mean?"),
    GAP_PICK(Skill.READ, 2, 11, "Which word fits?"),
    HEAR_PICK(Skill.LISTEN, 1, 11, "Which one did you hear?"),
    HEAR_MEANING(Skill.LISTEN, 2, 12, "Listen. What does it mean?"),
    DICTATE(Skill.LISTEN, 3, 17, "Type the missing word you hear"),
    SHADOW(Skill.SPEAK, 1, 13, "Listen, then say it"),
    SAY(Skill.SPEAK, 2, 15, "Say this aloud"),
    BUILD(Skill.WRITE, 1, 16, "Put it together"),
    GAP_TYPE(Skill.WRITE, 2, 14, "Write the missing word"),
    WRITE_ALL(Skill.WRITE, 3, 27, "Write this");

    companion object {
        fun of(skill: Skill, tier: Int) =
            entries.filter { it.skill == skill }.let { k -> k.lastOrNull { it.tier <= tier } ?: k.first() }
    }
}

sealed interface Card {
    val seconds: Int

    data class Hook(val chapter: Chapter) : Card { override val seconds = 8 }
    data class Teach(val chapter: Chapter, val idea: Idea) : Card { override val seconds = 10 + 4 * idea.steps.size }
    data class Meet(val chapter: Chapter, val phrase: Phrase) : Card { override val seconds = 8 }
    /** [again] is a second look at the same exchange, with a harder question. */
    data class Talk(val chapter: Chapter, val question: Question, val listen: Boolean, val options: List<String>, val again: Boolean = false) : Card {
        override val seconds = if (again) 22 else 18 + 6 * chapter.talk.size
    }
    data class Open(val chapter: Chapter, val task: Task) : Card { override val seconds = if (task.skill == Skill.WRITE) 45 else 35 }
    data class Drill(
        val chapter: Chapter,
        val phrase: Phrase,
        val kind: Kind,
        /** Choices for picking, loose words for building. */
        val options: List<String>,
        val review: Boolean,
        val retry: Boolean = false,
    ) : Card {
        override val seconds get() = kind.seconds
        val answer: String get() = when (kind) {
            Kind.MEANING, Kind.HEAR_MEANING -> phrase.english
            Kind.GAP_PICK, Kind.GAP_TYPE, Kind.DICTATE -> phrase.key
            else -> phrase.text
        }
    }
}

class DrillMaker(private val course: Course, private val rng: Random) {
    fun make(chapter: Chapter, phrase: Phrase, skill: Skill, tier: Int, review: Boolean, retry: Boolean = false): Card.Drill {
        var kind = Kind.of(skill, tier)
        if (kind == Kind.BUILD && phrase.text.tiles().size < 3) kind = Kind.GAP_TYPE
        val near = (chapter.phrases + course.at(chapter.level).flatMap { it.phrases }.shuffled(rng)).filter { it.id != phrase.id }
        fun three(right: String, pool: List<String>) = (listOf(right) + pool.filter {
            Grader.words(it, course.lang) != Grader.words(right, course.lang)
        }.distinct().take(2)).shuffled(rng)
        val options = when (kind) {
            Kind.MEANING, Kind.HEAR_MEANING -> three(phrase.english, near.map { it.english })
            Kind.GAP_PICK -> if (phrase.rivals.isNotEmpty()) (phrase.rivals + phrase.key).shuffled(rng) else three(phrase.key, near.map { it.key })
            Kind.HEAR_PICK -> three(phrase.text, near.map { it.text })
            Kind.BUILD -> {
                val own = phrase.text.tiles()
                val extra = if (own.size > 7) emptyList() else near.map { it.key }.filter { ' ' !in it && it !in own }.distinct().take(2)
                (own + extra).shuffled(rng)
            }
            else -> emptyList()
        }
        return Card.Drill(chapter, phrase, kind, options, review, retry)
    }
}

// ---------------------------------------------------------------- Planning

const val LESSON_SECONDS = 300

class Lesson(val lang: Lang, val chapter: Chapter?, val finishesChapter: Boolean, val cards: List<Card>)

class Planner(private val course: Course, private val rng: Random = Random.Default) {
    private val maker = DrillMaker(course, rng)

    /**
     * The next unfinished chapter at the learner's level or above, then what's left below, hardest first.
     */
    fun nextChapter(s: LangState): Chapter? {
        val open = open(s)
        return course.chapters.firstOrNull { it.id == s.half } ?: open.firstOrNull { it.level >= s.level } ?: open.maxByOrNull { it.level }
    }

    private fun open(s: LangState) = course.chapters.filter { it.id !in s.done && (s.heritage || !it.home) }

    fun isReview(s: LangState, today: Long): Boolean {
        val due = s.due(today)
        return nextChapter(s) == null || due > 15 || (s.lessons % 6 == 5 && due >= 6)
    }

    fun plan(
        s: LangState,
        today: Long,
        chosen: Chapter? = null,
        canListen: Boolean = true,
        canSpeak: Boolean = true,
    ): Lesson {
        val budget = LESSON_SECONDS / s.pace
        val skills = Skill.entries.filter { (it != Skill.LISTEN || canListen) && (it != Skill.SPEAK || canSpeak) }
        val mix = SkillMix(s, skills)
        val chapter = chosen ?: if (isReview(s, today)) null else nextChapter(s)

        fun tier(skill: Skill, p: Phrase, c: Chapter, earlier: Int) =
            1 + (s.mem[p.id]?.tally?.get(skill.ordinal) ?: 0) + earlier +
                (if (s.ability[skill.ordinal] - c.level.ordinal >= 0.7f) 1 else 0) +
                // Someone who grew up with it needs no help recognising words; they need to spell them.
                (if (s.heritage) (if (skill == Skill.LISTEN) 2 else 1) else 0)

        // Most overdue first. In a review-only lesson, top up with whatever is weakest.
        val fresh = chapter?.phrases.orEmpty().map { it.id }.toSet()
        val waiting = s.mem.entries.filter { it.key !in fresh && course.find(it.key) != null }
            .sortedByDescending { it.value.urgency(today) }
            .filter { chapter == null || it.value.due <= today }
            .map { it.key }.toMutableList()
        val everything = waiting.toList()

        fun reviews(seconds: Float): List<Card.Drill> {
            val out = mutableListOf<Card.Drill>()
            var left = seconds
            while (everything.isNotEmpty() && left > 0) {
                if (waiting.isEmpty()) { if (chapter != null) break; waiting += everything }
                val skill = mix.next()
                val id = waiting.take(5).minBy { s.mem.getValue(it).tally[skill.ordinal] }
                waiting.remove(id)
                val (c, p) = course.find(id)!!
                val card = maker.make(c, p, skill, tier(skill, p, c, out.count { it.phrase == p && it.kind.skill == skill }), review = true)
                if (card.seconds > left + 6) break
                out += card
                left -= card.seconds
            }
            return out
        }

        if (chapter == null) return Lesson(course.lang, null, false, reviews(budget))

        // A slow, careful learner gets the chapter over two days instead of a ten-minute lesson.
        val secondHalf = s.half == chapter.id
        val i = Skill.LISTEN.ordinal
        val listen = canListen && s.ability[i] <= s.ability[Skill.READ.ordinal] + 0.3f
        val allTalks = chapter.questions.mapIndexed { n, q ->
            Card.Talk(chapter, q, listen && n == 0, (q.wrong + q.answer).shuffled(rng), again = n > 0)
        }
        val allTasks = chapter.tasks.filter { it.skill in skills }.map { Card.Open(chapter, it) }
        val whole = 8 + chapter.ideas.sumOf { Card.Teach(chapter, it).seconds } + 8 * chapter.phrases.size + (allTalks + allTasks).sumOf { it.seconds }
        val split = !secondHalf && whole > budget * 0.62f
        val phrases = when {
            secondHalf -> chapter.phrases.drop(3)
            split -> chapter.phrases.take(3)
            else -> chapter.phrases
        }
        val ideas = if (secondHalf) emptyList() else chapter.ideas
        val talks = if (split) emptyList() else allTalks
        val tasks = when { split -> allTasks.take(1); secondHalf -> allTasks.drop(1); else -> allTasks }

        val used = ideas.sumOf { Card.Teach(chapter, it).seconds } + 8 + 8 * phrases.size + (talks + tasks).sumOf { it.seconds }
        val practice = budget - used
        val warmUp = reviews(practice * 0.35f)
        var left = practice - warmUp.sumOf { it.seconds }

        val made = mutableListOf<Card.Drill>()
        fun drill(pool: List<Phrase>): Card.Drill {
            val skill = mix.next()
            val candidates = pool.filter { it != made.lastOrNull()?.phrase }.ifEmpty { pool }
            val p = candidates.minWith(
                compareBy({ q -> made.count { it.phrase == q } }, { q -> made.count { it.phrase == q && it.kind.skill == skill } }),
            )
            val card = maker.make(chapter, p, skill, tier(skill, p, chapter, made.count { it.phrase == p && it.kind.skill == skill }), review = false)
            made += card
            left -= card.seconds
            return card
        }

        val cards = mutableListOf<Card>()
        cards += warmUp
        cards += Card.Hook(chapter)
        val groups = phrases.chunked(if (ideas.size >= 3) 2 else 3)
        for (i in 0 until maxOf(ideas.size, groups.size)) {
            ideas.getOrNull(i)?.let { cards += Card.Teach(chapter, it) }
            groups.getOrNull(i)?.let { g ->
                g.forEach { cards += Card.Meet(chapter, it) }
                cards += drill(g)
            }
        }
        cards += talks
        // Every skill gets a turn, however tight the budget.
        val pool = if (secondHalf) chapter.phrases else phrases
        while (left > 6 || (cards.filterIsInstance<Card.Drill>().map { it.kind.skill }.toSet().size < skills.size)) cards += drill(pool)
        // Free production comes last, once the pieces are warm.
        cards += tasks
        return Lesson(course.lang, chapter, finishesChapter = !split, cards)
    }
}

/** Shares out exercises: every skill once, then extra turns for whichever is lagging behind. */
class SkillMix(s: LangState, private val skills: List<Skill>) {
    private val weight = skills.associateWith { (1f + s.overall - s.ability[it.ordinal]).coerceIn(0.6f, 2f) }
    private val given = skills.associateWith { 0 }.toMutableMap()

    fun next(): Skill {
        val pick = skills.filter { given[it] == 0 }.maxByOrNull { weight.getValue(it) }
            ?: skills.maxBy { weight.getValue(it) / (given.getValue(it) + 0.5f) }
        given[pick] = given.getValue(pick) + 1
        return pick
    }
}

// ---------------------------------------------------------------- Running a lesson

class Session(val lesson: Lesson, private val course: Course, private val pace: Float, rng: Random = Random.Default) {
    private val maker = DrillMaker(course, rng)
    val queue = lesson.cards.toMutableList()
    var at = 0
        private set
    var elapsed = 0f
        private set
    private var estimated = 0f
    private var retries = 0
    val results = mutableListOf<Pair<Skill, Boolean>>()

    val card get() = queue.getOrNull(at)
    val done get() = at >= queue.size
    /** This lesson's own measure of speed, blended into the learner's running pace. */
    val measuredPace get() = if (estimated < 30) pace else (elapsed / estimated).coerceIn(0.5f, 2.5f)

    /** Move on. A missed drill comes back once, one step easier; the tail is trimmed if time is running out. */
    fun next(seconds: Float, right: Boolean? = null) {
        val c = card ?: return
        elapsed += seconds.coerceAtMost(60f) // a card left open while the kettle boils isn't study time
        estimated += c.seconds
        if (c is Card.Drill && right != null && !c.retry) results += c.kind.skill to right
        if (c is Card.Open && right != null) results += c.task.skill to right
        if (c is Card.Talk && right != null) results += (if (c.listen) Skill.LISTEN else Skill.READ) to right
        if (c is Card.Drill && right == false && !c.retry && retries < 3) {
            retries++
            val again = maker.make(c.chapter, c.phrase, c.kind.skill, c.kind.tier - 1, c.review, retry = true)
            queue.add(min(at + 4, queue.size), again)
        }
        at++
        trim()
    }

    /** For a crowded train or a quiet room: drop this skill for the rest of the lesson. */
    fun without(skill: Skill) {
        val rest = queue.drop(at).filterNot { it is Card.Drill && it.kind.skill == skill || it is Card.Open && it.task.skill == skill }
            .map { if (skill == Skill.LISTEN && it is Card.Talk) it.copy(listen = false) else it }
        while (queue.size > at) queue.removeAt(queue.lastIndex)
        queue += rest
    }

    private fun trim() {
        fun projected() = elapsed + queue.drop(at).sumOf { it.seconds } * pace
        while (projected() > LESSON_SECONDS * 1.12f) {
            val i = (queue.lastIndex downTo at).firstOrNull { i ->
                val d = queue[i] as? Card.Drill
                // Keep missed phrases, and keep at least one turn of every skill.
                d != null && !d.retry && queue.withIndex().any { (j, o) -> j != i && o is Card.Drill && o.kind.skill == d.kind.skill }
            } ?: return
            queue.removeAt(i)
        }
    }
}

// ---------------------------------------------------------------- Placement

/**
 * Twelve questions, each at the level most in doubt. Keeps a probability for "knows everything below level n"
 * and updates it with every answer, allowing for slips and lucky guesses.
 */
class Placement(
    private val course: Course, private val canListen: Boolean, private val rng: Random = Random.Default,
    private val heritage: Boolean = false,
) {
    private val maker = DrillMaker(course, rng)
    private val asked = mutableSetOf<String>()
    private val belief = FloatArray(course.top.ordinal + 2) { 1f / (course.top.ordinal + 2) }
    private val lean = FloatArray(4)
    private var bottom = 0
    var count = 0
        private set
    val total = 12

    fun next(): Card.Drill? {
        if (count >= total || bottom >= 3) return null
        // The question that would split the remaining doubt most evenly.
        val level = Level.entries.filter { it <= course.top }
            .minBy { l -> abs(belief.drop(l.ordinal + 1).sum() - 0.5f) }
        val (c, p) = course.at(level).filter { heritage || !it.home }.flatMap { c -> c.phrases.map { c to it } }.filter { it.second.id !in asked }.random(rng)
        asked += p.id
        // Fluent speakers can guess any meaning, so test forms: choose one, or spell one they hear.
        // Hearing it matters, because they know too many good words for a bare gap.
        val (skill, tier) = if (heritage) { if (count % 3 == 0 || !canListen) Skill.READ to 2 else Skill.LISTEN to 3 } else when (count % 3) {
            0 -> Skill.READ to 1
            1 -> if (canListen) Skill.LISTEN to 2 else Skill.READ to 2
            else -> if (count >= 5) Skill.WRITE to 2 else Skill.READ to 2
        }
        return maker.make(c, p, skill, tier, review = false)
    }

    fun answer(card: Card.Drill, right: Boolean) {
        count++
        if (!right && card.chapter.level == Level.A1) bottom++
        val sign = if (right) 1 else -1
        val guess = if (card.options.isEmpty()) 0.05f else 0.25f
        for (known in belief.indices) {
            val p = if (known > card.chapter.level.ordinal) 0.92f else guess
            belief[known] *= if (right) p else 1 - p
        }
        val total = belief.sum()
        for (i in belief.indices) belief[i] /= total
        lean[card.kind.skill.ordinal] += sign * 0.08f
    }

    /** Start at the first level that isn't solid yet. */
    fun result() = FloatArray(4) { i ->
        val base = belief.withIndex().sumOf { (n, p) -> (n * p).toDouble() }.toFloat() + 0.15f
        val most = course.top.ordinal + 0.5f
        if (heritage) return@FloatArray when (Skill.entries[i]) {
            Skill.LISTEN, Skill.SPEAK -> maxOf(base, 3.2f)
            else -> base
        }.coerceIn(0f, most)
        (if (i == Skill.SPEAK.ordinal) base - 0.3f else base + lean[i].coerceIn(-0.3f, 0.3f)).coerceIn(0f, most)
    }
}

// ---------------------------------------------------------------- Grading

enum class Verdict { RIGHT, CLOSE, WRONG }
class Heard(val score: Float, val hits: List<Boolean>)

object Grader {
    fun words(s: String, lang: Lang): List<String> {
        var t = s.lowercase().replace('’', '\'')
        t = if (lang == Lang.RU) t.replace(STRESS.toString(), "").replace('ё', 'е')
        else Normalizer.normalize(t, Normalizer.Form.NFC).replace("œ", "oe")
        return t.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    }

    /** é to e, ç to c. French only: in Russian it would turn й into и. */
    private fun fold(w: String, lang: Lang) =
        if (lang == Lang.FR) Normalizer.normalize(w, Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "") else w

    /**
     * Typing slips are forgiven, but never in the last two letters: that's where both languages keep their
     * grammar, and "книга" for "книгу" is a real mistake. So is a soft sign: "учится" isn't "учиться".
     * [strict] forgives nothing, for lessons that are about spelling.
     */
    fun typed(given: String, target: String, lang: Lang, strict: Boolean = false): Verdict {
        val g = words(given, lang)
        val t = words(target, lang)
        if (g == t) return Verdict.RIGHT
        if (strict) return Verdict.WRONG
        val gf = g.map { fold(it, lang) }
        val tf = t.map { fold(it, lang) }
        if (gf == tf) return Verdict.CLOSE
        if (gf.size != tf.size) return Verdict.WRONG
        val off = gf.zip(tf).filter { it.first != it.second }
        val (a, b) = off.singleOrNull() ?: return Verdict.WRONG
        val slip = b.length >= 5 && a.takeLast(2) == b.takeLast(2) && distance(a, b) == 1 &&
            (lang == Lang.FR || a.replace("ь", "") != b.replace("ь", ""))
        return if (slip) Verdict.CLOSE else Verdict.WRONG
    }

    /** Speech recognition mishears, so this scores how many of the words came through, in order. */
    fun spoken(heard: List<String>, target: String, lang: Lang): Heard {
        val t = words(target, lang).map { fold(it, lang) }
        return heard.map { h -> align(words(h, lang).map { fold(it, lang) }, t) }
            .maxByOrNull { it.score } ?: Heard(0f, t.map { false })
    }

    private fun same(a: String, b: String) = a == b || a.all { it.isDigit() } ||
        (b.length >= 4 && distance(a, b) <= if (b.length >= 7) 2 else 1)

    private fun align(h: List<String>, t: List<String>): Heard {
        val best = Array(h.size + 1) { IntArray(t.size + 1) }
        for (i in h.indices.reversed()) for (j in t.indices.reversed()) {
            best[i][j] = maxOf(best[i + 1][j], best[i][j + 1], if (same(h[i], t[j])) 1 + best[i + 1][j + 1] else 0)
        }
        val hits = MutableList(t.size) { false }
        var i = 0
        var j = 0
        while (i < h.size && j < t.size) when {
            same(h[i], t[j]) && best[i][j] == 1 + best[i + 1][j + 1] -> { hits[j] = true; i++; j++ }
            best[i + 1][j] >= best[i][j + 1] -> i++
            else -> j++
        }
        return Heard(if (t.isEmpty()) 0f else hits.count { it } / t.size.toFloat(), hits)
    }

    /** Edit distance, counting two swapped neighbours as one slip. */
    fun distance(a: String, b: String): Int {
        if (abs(a.length - b.length) > 3) return 99
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = min(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }
}
