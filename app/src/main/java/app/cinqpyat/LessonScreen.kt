package app.cinqpyat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.Locale as UiLocale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the cards need from the outside world. */
class Stage(val lang: Lang, val speech: Speech, val marks: Boolean, val beginner: Boolean, val strict: Boolean = false, private val muted: () -> Boolean) {
    val quiet get() = muted()
    fun say(text: String, slow: Boolean = false, pitch: Float = 1f, then: () -> Unit = {}) = speech.say(text, lang, slow, pitch, then)
    fun auto(text: String, then: () -> Unit = {}) { if (!quiet) say(text, then = then) }
}

/** Plays a session from first card to last, saving every answer as it happens. */
@Composable
fun LessonScreen(app: Store, course: Course, speech: Speech, session: Session, onDone: () -> Unit, onLeave: () -> Unit, onKnown: (Chapter) -> Unit = {}) {
    val lang = session.lesson.lang
    val s = app[lang]
    var tick by remember(session) { mutableIntStateOf(session.at) }
    var muted by remember(session) { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var since by remember(session) { mutableStateOf(System.nanoTime()) }
    val stage = remember(session) {
        Stage(lang, speech, app.stressMarks, beginner = s.level == Level.A1 && !s.heritage, strict = s.heritage) { muted }
    }
    DisposableEffect(session) { onDispose { speech.stop() } }
    BackHandler { asking = true }

    // What was typed, picked or said when it wasn't quite right.
    var slip by remember(session) { mutableStateOf<String?>(null) }
    fun finish() {
        app.edit { s.complete(session.lesson, today(), session.measuredPace, session.results) }
        onDone()
    }

    fun advance(right: Boolean? = null) {
        val card = session.card ?: return
        speech.stop()
        val seconds = (System.nanoTime() - since) / 1e9f
        since = System.nanoTime()
        if (right != null) app.edit {
            val trust = if (session.lesson.chapter?.personal == true) 0.5f else 1f
            when {
                card is Card.Drill && !card.retry -> {
                    s.record(card.phrase.id, card.kind.skill, card.kind.tier, card.chapter.level, right, today(), if (card.chapter.personal) 0.5f else 1f)
                    slip?.let { s.missed(Miss(card.phrase.id, card.kind.skill, card.phrase.text, card.answer, it)) }
                }
                card is Card.Open -> s.rate(card.task.skill, card.chapter.level.ordinal.toFloat(), right, trust)
                card is Card.Talk -> s.rate(if (card.listen) Skill.LISTEN else Skill.READ, card.chapter.level.ordinal.toFloat(), right, trust)
                else -> {}
            }
        }
        slip = null
        session.next(seconds, right)
        if (session.done) finish()
        tick++
    }

    val p = LocalPalette.current
    val card = remember(tick) { session.card } ?: return
    val poster = card is Card.Hook
    Column(Modifier.fillMaxSize().background(if (poster) p.hue else p.paper).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyph.CLOSE, "Leave the lesson", Color.Transparent, if (poster) p.onHue else p.ink) { asking = true }
            val progress by animateFloatAsState(session.at / session.queue.size.toFloat(), label = "progress")
            Box(
                Modifier.weight(1f).padding(horizontal = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (poster) Color.White.copy(alpha = 0.3f) else p.line)
                    .semantics { contentDescription = "Card ${session.at + 1} of ${session.queue.size}" },
            ) { Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (poster) p.pop else p.hue)) }
            val left = ((LESSON_SECONDS - session.elapsed) / 60).let { if (it < 1) "<1 min" else "${kotlin.math.ceil(it).toInt()} min" }
            Text(left, Modifier.padding(horizontal = 8.dp), color = if (poster) p.onHue else p.quiet, style = Type.small)
        }
        AnimatedContent(
            targetState = tick to card,
            modifier = Modifier.weight(1f).widthIn(max = 560.dp),
            transitionSpec = { (slideInHorizontally { it / 5 } + fadeIn()) togetherWith fadeOut() },
            label = "card",
        ) { (n, c) ->
            // The outgoing card is only fading away; it must not take taps or answers.
            fun go(right: Boolean? = null) { if (n == tick) advance(right) }
            fun skip(skill: Skill) {
                if (n != tick) return
                speech.stop()
                if (skill == Skill.LISTEN) muted = true
                session.without(skill)
                if (session.done) finish()
                tick++
            }
            when (c) {
                is Card.Hook -> HookCard(c, onKnown = { if (n == tick) onKnown(c.chapter) }) { go() }
                is Card.Teach -> TeachCard(c, stage) { go() }
                is Card.Meet -> MeetCard(c, stage) { go() }
                is Card.Talk -> TalkCard(c, stage, onQuiet = { skip(Skill.LISTEN) }) { go(it) }
                is Card.Open -> OpenCard(c, stage, onSkip = { skip(Skill.SPEAK) }) { go(it) }
                is Card.Drill -> DrillCard(c, stage, onSlip = { slip = it }, onSkip = { skip(c.kind.skill) }) { go(it) }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Stop here?") },
        text = { Text("Your answers so far are saved. The chapter will start again next time.") },
        confirmButton = { TextButton({ asking = false }) { Text("Keep going") } },
        dismissButton = { TextButton({ asking = false; onLeave() }) { Text("Stop") } },
    )
}

/** Scrolling content above, actions pinned below where a thumb can reach. */
@Composable
fun CardFrame(bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.(room: Dp) -> Unit) = Column(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.weight(1f)) {
        val room = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp)) { content(room) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, content = bottom)
}

@Composable
fun HookCard(c: Card.Hook, onKnown: () -> Unit = {}, onNext: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onNext).padding(24.dp)) {
        Picture(c.chapter.picture, p, Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        if (c.chapter.personal) Text("Written for you", Modifier.padding(bottom = 6.dp), style = Type.small, color = p.onHue)
        Text(c.chapter.title, style = Type.title.copy(fontSize = Type.giant.fontSize, lineHeight = Type.giant.lineHeight), color = p.onHue)
        Spacer(Modifier.height(12.dp))
        Text(c.chapter.hook, style = Type.body, color = p.onHue)
        Spacer(Modifier.height(24.dp))
        BigButton("Show me", back = p.pop, front = DeepInk, onClick = onNext)
        QuietButton("I know this. Skip it", Modifier.fillMaxWidth(), color = p.onHue, onClick = onKnown)
    }
}

/** One idea. Each tap changes the sentence, and the change is what's being taught. */
@Composable
fun TeachCard(c: Card.Teach, stage: Stage, onNext: () -> Unit) {
    val p = LocalPalette.current
    val steps = c.idea.steps
    var shown by remember { mutableIntStateOf(1) }
    val all = shown == steps.size
    fun tap() { if (all) onNext() else shown++ }
    Box(Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = ::tap)) {
        CardFrame(bottom = { BigButton(if (all) "Got it" else "What changes?", onClick = ::tap) }) { room ->
            Text(c.idea.title, style = Type.title, color = p.ink)
            Spacer(Modifier.height(10.dp))
            Text(c.idea.body, style = Type.body, color = p.ink)
            Spacer(Modifier.height(28.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.soft).heightIn(min = room * 0.6f).padding(24.dp).animateContentSize(),
                Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            ) {
                steps.take(shown).forEachIndexed { i, step ->
                    val now = i == shown - 1
                    val fade by animateFloatAsState(if (now) 1f else 0.62f, label = "fade")
                    Text(step.styled(p, stage.marks), Modifier.alpha(fade), color = p.ink, style = if (now) Type.giant else Type.phrase)
                }
                AnimatedVisibility(all) { Text(c.idea.gloss, style = Type.body, color = p.quiet) }
            }
        }
    }
}

@Composable
fun MeetCard(c: Card.Meet, stage: Stage, onNext: () -> Unit) {
    val p = LocalPalette.current
    LaunchedEffect(Unit) { stage.auto(c.phrase.text) }
    CardFrame(bottom = { BigButton("Next", onClick = onNext) }) { room ->
        Text("New phrase", style = Type.small, color = p.quiet)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.soft).heightIn(min = room * 0.62f).padding(24.dp), Arrangement.Center) {
            Text(c.phrase.rich.styled(p, stage.marks), style = Type.giant, color = p.ink)
            if (stage.lang == Lang.RU && stage.beginner) {
                Spacer(Modifier.height(8.dp))
                Text(c.phrase.text.latin(), style = Type.body, color = p.quiet)
            }
            Spacer(Modifier.height(16.dp))
            Text(c.phrase.english, style = Type.body, color = p.ink)
        }
        Spacer(Modifier.height(20.dp))
        Listen(c.phrase.text, stage)
    }
}

@Composable
fun Listen(text: String, stage: Stage) {
    val p = LocalPalette.current
    if (stage.speech.hasVoice(stage.lang) == false) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoundButton(Glyph.SOUND, "Play", p.hue, p.onHue, 56.dp) { stage.say(text) }
        QuietButton("Slower", color = p.ink) { stage.say(text, slow = true) }
    }
}

/** A short exchange, read or overheard, and one question to check it landed. */
@Composable
fun TalkCard(c: Card.Talk, stage: Stage, onQuiet: () -> Unit, onDone: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val lines = c.chapter.talk
    val q = c.question
    var picked by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableIntStateOf(-1) }
    var english by remember { mutableStateOf(false) }
    val hidden = c.listen && picked == null
    fun play(from: Int = 0) {
        if (from >= lines.size) { playing = -1; return }
        playing = from
        stage.say(lines[from].text, pitch = if (lines[from].speaker == "A") 1.08f else 0.86f) { play(from + 1) }
    }
    LaunchedEffect(Unit) { if (c.listen) play() }
    CardFrame(bottom = {
        if (picked == null) { if (c.listen) QuietButton("Can't listen now", onClick = onQuiet) }
        else BigButton("Continue") { onDone(picked == q.answer) }
    }) {
        Text(if (c.listen) "Listen in" else if (c.again) "Read between the lines" else "Read along", style = Type.title, color = p.ink)
        Spacer(Modifier.height(16.dp))
        lines.forEachIndexed { i, line ->
            val mine = line.speaker != "A"
            Box(Modifier.fillMaxWidth().padding(vertical = 5.dp), if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Column(
                    Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp, 20.dp, if (mine) 4.dp else 20.dp, if (mine) 20.dp else 4.dp))
                        .background(if (playing == i) p.pop else if (mine) p.soft else p.card)
                        .clickable { if (hidden) play(i) else stage.say(line.text) }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    val ink = if (playing == i) DeepInk else p.ink
                    if (hidden) Icon(Glyph.SOUND, ink) else Text(line.text.shown(stage.marks), style = Type.line, color = ink)
                    if (english && !hidden) Text(line.english, style = Type.small, color = ink.copy(alpha = 0.75f))
                }
            }
        }
        Row {
            if (c.listen) QuietButton("Play it again", color = p.ink) { play() }
            if (picked != null) QuietButton(if (english) "Hide English" else "Show English", color = p.ink) { english = !english }
        }
        Spacer(Modifier.height(14.dp))
        Text(q.ask, style = Type.head, color = p.ink)
        Spacer(Modifier.height(10.dp))
        c.options.forEach { o -> Choice(o, picked, q.answer, false) { stage.speech.stop(); playing = -1; picked = o } }
    }
}

/** No single right answer: say or write your own, then judge it against a model. */
@Composable
fun OpenCard(c: Card.Open, stage: Stage, onSkip: () -> Unit, onDone: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val writing = c.task.skill == Skill.WRITE
    var typed by remember { mutableStateOf("") }
    var compare by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    if (writing && !compare) LaunchedEffect(typed, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text(if (writing) "Write it your way" else "Say it your way", style = Type.head, color = p.ink)
            Spacer(Modifier.height(12.dp))
            Text(c.task.prompt, style = Type.body, color = p.ink)
            Spacer(Modifier.height(18.dp))
            if (writing && (!compare || typed.isNotBlank())) Field(typed, compare)
            if (compare) {
                Spacer(Modifier.height(18.dp))
                Text("One good answer", style = Type.small, color = p.quiet)
                Spacer(Modifier.height(6.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.soft).padding(20.dp)) {
                    Text(c.task.model.shown(stage.marks), style = Type.line.copy(fontSize = Type.head.fontSize, lineHeight = Type.phrase.lineHeight * 0.85f), color = p.ink)
                }
                Spacer(Modifier.height(14.dp))
                Listen(c.task.model, stage)
            }
        }
        if (compare) Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            BigButton("Mine works too") { onDone(true) }
            BigButton("Mine needs work", back = p.soft, front = p.ink) { onDone(false) }
        } else if (writing) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                QuietButton("Show me one", Modifier.weight(1f)) { compare = true }
                BigButton("Compare", Modifier.weight(1f), enabled = typed.isNotBlank()) { compare = true }
            }
            Keyboard(stage.lang, typed, spaces = true) { typed = it }
        } else Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BigButton("I've said it. Let me compare") { compare = true; stage.auto(c.task.model) }
            QuietButton("Can't speak now", onClick = onSkip)
        }
    }
}

@Composable
fun Choice(text: String, picked: String?, answer: String, target: Boolean, onPick: () -> Unit) {
    val p = LocalPalette.current
    val right = picked != null && text == answer
    val wrong = picked == text && text != answer
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(16.dp))
            .background(if (right) p.rightSoft else if (wrong) p.wrongSoft else p.card)
            .border(1.5.dp, if (right) p.right else p.line, RoundedCornerShape(16.dp))
            .clickable(enabled = picked == null, role = Role.Button, onClick = onPick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = if (target) Type.line else Type.body, color = p.ink)
        if (right) Icon(Glyph.CHECK, p.right) else if (wrong) Icon(Glyph.CROSS, p.ink)
    }
}

// ---------------------------------------------------------------- Drills

/** [note] is a word of explanation shown with the verdict; [given] is the learner's own answer, when it wasn't quite right. */
private class Result(val verdict: Verdict, val note: String? = null, val given: String? = null)

@Composable
fun DrillCard(c: Card.Drill, stage: Stage, placement: Boolean = false, onSlip: (String) -> Unit = {}, onSkip: () -> Unit = {}, onDone: (Boolean) -> Unit) {
    val p = LocalPalette.current
    var result by remember { mutableStateOf<Result?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    val kind = c.kind
    val typing = kind == Kind.GAP_TYPE || kind == Kind.DICTATE || kind == Kind.WRITE_ALL
    val full = c.phrase.text

    fun settle(r: Result) {
        result = r
        r.given?.takeIf { it.isNotBlank() }?.let(onSlip)
        if (kind.skill != Skill.LISTEN || placement) stage.auto(full)
    }
    fun check() = settle(
        when (Grader.typed(typed, c.answer, stage.lang, stage.strict)) {
            Verdict.RIGHT -> Result(Verdict.RIGHT)
            Verdict.CLOSE -> Result(Verdict.CLOSE, "Nearly. Check the spelling:", typed.trim())
            Verdict.WRONG -> Result(Verdict.WRONG, "You wrote “${typed.trim()}”. It's", typed.trim())
        },
    )
    LaunchedEffect(Unit) { if (kind.skill == Skill.LISTEN || kind == Kind.SHADOW) stage.say(full) }
    val scroll = rememberScrollState()
    // On a small phone the keyboard leaves little room; keep what's being typed in view.
    if (kind == Kind.WRITE_ALL) LaunchedEffect(typed, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 12.dp)) {
            val tag = when { placement -> null; c.retry -> "Once more"; c.review -> "From an earlier lesson"; else -> null }
            if (tag != null) Text(tag, Modifier.padding(bottom = 4.dp), style = Type.small, color = p.quiet)
            Text(kind.ask, style = Type.head, color = p.ink)
            Spacer(Modifier.height(20.dp))
            when (kind) {
                Kind.MEANING -> { Target(full, stage); Spacer(Modifier.height(24.dp)) }
                Kind.GAP_PICK, Kind.GAP_TYPE -> {
                    Gap(c, stage, if (kind == Kind.GAP_TYPE) typed else picked.orEmpty(), result != null)
                    Spacer(Modifier.height(10.dp))
                    Text(c.phrase.english, style = Type.body, color = p.quiet)
                    Spacer(Modifier.height(20.dp))
                }
                Kind.DICTATE -> { Listen(full, stage); Spacer(Modifier.height(18.dp)); Gap(c, stage, typed, result != null) }
                Kind.HEAR_PICK, Kind.HEAR_MEANING -> { Listen(full, stage); Spacer(Modifier.height(24.dp)) }
                Kind.SHADOW -> { Target(full, stage); Spacer(Modifier.height(8.dp)); Text(c.phrase.english, style = Type.body, color = p.quiet); Spacer(Modifier.height(16.dp)); Listen(full, stage) }
                Kind.SAY, Kind.BUILD, Kind.WRITE_ALL -> { Text(c.phrase.english, style = Type.title, color = p.ink); Spacer(Modifier.height(20.dp)) }
            }
            when {
                c.options.isNotEmpty() && kind != Kind.BUILD -> c.options.forEach { o ->
                    val target = kind == Kind.GAP_PICK || kind == Kind.HEAR_PICK
                    Choice(o.shown(stage.marks), picked, c.answer.shown(stage.marks), target) {
                        picked = o.shown(stage.marks)
                        settle(if (o == c.answer) Result(Verdict.RIGHT) else Result(Verdict.WRONG, given = o))
                    }
                }
                kind == Kind.BUILD -> Build(c, stage, result != null) { made ->
                    settle(if (Grader.words(made, stage.lang) == Grader.words(full, stage.lang)) Result(Verdict.RIGHT) else Result(Verdict.WRONG, "You wrote “${made.shown(stage.marks)}”. It's", made))
                }
                kind == Kind.WRITE_ALL -> Field(typed, result != null)
                kind.skill == Skill.SPEAK && result == null -> Speak(c, stage) { settle(it) }
            }
        }
        val r = result
        if (r != null) Feedback(c, stage, r) { onDone(r.verdict != Verdict.WRONG) }
        else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val skip: Pair<String, () -> Unit>? = when {
                placement -> "I don't know" to { onDone(false) }
                kind.skill == Skill.LISTEN -> "Can't listen now" to onSkip
                kind.skill == Skill.SPEAK -> "Can't speak now" to onSkip
                typing -> "Show me the answer" to { settle(Result(Verdict.WRONG)) }
                else -> null
            }
            if (typing) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    skip?.let { QuietButton(it.first, Modifier.weight(1f), onClick = it.second) }
                    BigButton("Check", Modifier.weight(1f), enabled = typed.isNotBlank(), onClick = ::check)
                }
                Keyboard(stage.lang, typed, spaces = kind == Kind.WRITE_ALL) { typed = it }
            } else skip?.let { QuietButton(it.first, Modifier.padding(8.dp), onClick = it.second) }
        }
    }
}

@Composable
private fun Target(text: String, stage: Stage) = Text(text.shown(stage.marks), style = Type.phrase, color = LocalPalette.current.ink)

/** The sentence with its key word missing, or filled with whatever the learner has so far. */
@Composable
private fun Gap(c: Card.Drill, stage: Stage, given: String, done: Boolean) {
    val p = LocalPalette.current
    Text(
        buildAnnotatedString {
            c.phrase.rich.parts.forEach { part ->
                when {
                    !part.marked -> append(part.text.shown(stage.marks))
                    done -> withStyle(SpanStyle(background = p.pop, color = DeepInk)) { append(part.text.shown(stage.marks)) }
                    else -> withStyle(SpanStyle(color = if (p.dark) p.pop else p.hue, textDecoration = TextDecoration.Underline)) {
                        append(given.ifEmpty { " ".repeat(8) })
                    }
                }
            }
        },
        style = Type.phrase, color = p.ink,
    )
}

@Composable
private fun Field(text: String, done: Boolean) {
    val p = LocalPalette.current
    Box(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(16.dp)).background(p.card)
            .border(1.5.dp, if (done) p.line else p.hue, RoundedCornerShape(16.dp)).padding(16.dp),
    ) { Text(if (done) text else "$text|", style = Type.phrase.copy(fontSize = Type.head.fontSize * 1.1f), color = p.ink) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Build(c: Card.Drill, stage: Stage, done: Boolean, onMade: (String) -> Unit) {
    val p = LocalPalette.current
    val placed = remember { mutableStateListOf<Int>() }
    @Composable fun tile(i: Int, ghost: Boolean, onTap: () -> Unit) = Box(
        Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(12.dp)).background(if (ghost) p.line else p.card)
            .border(1.5.dp, p.line, RoundedCornerShape(12.dp)).clickable(enabled = !done && !ghost, role = Role.Button, onClick = onTap)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Text(c.options[i].shown(stage.marks), Modifier.alpha(if (ghost) 0f else 1f), style = Type.line, color = p.ink) }

    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(16.dp)).background(p.soft).padding(12.dp),
        Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp),
    ) { placed.toList().forEach { i -> tile(i, false) { placed.remove(i) } } }
    Spacer(Modifier.height(18.dp))
    if (!done) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            c.options.indices.forEach { i -> tile(i, i in placed) { placed.add(i) } }
        }
        Spacer(Modifier.height(18.dp))
        BigButton("Check", enabled = placed.isNotEmpty()) { onMade(placed.joinToString(" ") { c.options[it] }) }
    }
}

@Composable
private fun Speak(c: Card.Drill, stage: Stage, onResult: (Result) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val text = c.phrase.text
    var live by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf<Heard?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    var self by remember { mutableStateOf(!stage.speech.canHear(stage.lang)) }
    var revealed by remember { mutableStateOf(false) }

    fun listen() {
        live = true; note = null
        stage.speech.listen(stage.lang) { h ->
            live = false
            when (h) {
                is Hearing.Words -> {
                    tries++
                    val got = Grader.spoken(h.guesses, text, stage.lang)
                    if (got.score >= 0.75f) onResult(Result(Verdict.RIGHT))
                    else if (tries >= 2) onResult(Result(Verdict.WRONG, "I heard “${h.guesses.first()}”", h.guesses.first()))
                    else { heard = got; note = "I heard “${h.guesses.first()}”. Try once more." }
                }
                Hearing.Nothing -> note = "I didn't catch that. Tap and try again."
                Hearing.Unavailable -> { self = true; note = "Speech recognition isn't available for ${stage.lang.title} right now, so you be the judge." }
            }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else { self = true; note = "Without the microphone, you be the judge." }
    }

    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (self) {
            note?.let { Text(it, style = Type.small, color = p.quiet, textAlign = TextAlign.Center); Spacer(Modifier.height(14.dp)) }
            if (!revealed) BigButton("I've said it. Let me compare") { revealed = true; stage.auto(text) }
            else {
                Target(text, stage)
                Spacer(Modifier.height(16.dp))
                BigButton("Sounded right") { onResult(Result(Verdict.RIGHT)) }
                Spacer(Modifier.height(8.dp))
                BigButton("Not yet", back = p.soft, front = p.ink) { onResult(Result(Verdict.WRONG)) }
            }
        } else {
            RoundButton(if (live) Glyph.STOP else Glyph.MIC, if (live) "Stop" else "Speak", if (live) p.pop else p.hue, if (live) DeepInk else p.onHue, 96.dp) {
                when {
                    live -> { stage.speech.stop(); live = false }
                    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
                    else -> ask.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(if (live) "Listening…" else note ?: "Tap, then speak", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = p.ink, textAlign = TextAlign.Center)
            heard?.let { h -> if (!live) Text(
                buildAnnotatedString {
                    // Each printed word may hold several graded ones (m'appelle), so light it only if all came through.
                    var at = 0
                    text.tiles().forEach { w ->
                        val n = Grader.words(w, stage.lang).size
                        val ok = (at until at + n).all { h.hits.getOrElse(it) { false } }
                        at += n
                        withStyle(if (ok) SpanStyle(color = p.right) else SpanStyle(textDecoration = TextDecoration.Underline)) { append(w.shown(stage.marks)) }
                        append(" ")
                    }
                },
                Modifier.padding(top = 14.dp), style = Type.phrase, color = p.ink, textAlign = TextAlign.Center,
            ) }
            if (note != null && !live) QuietButton("Let me judge it myself") { self = true; note = null }
        }
    }
}

@Composable
private fun Feedback(c: Card.Drill, stage: Stage, r: Result, onNext: () -> Unit) {
    val p = LocalPalette.current
    val ok = r.verdict != Verdict.WRONG
    AnimatedVisibility(remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }, enter = slideInVertically { it } + fadeIn()) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(if (ok) p.rightSoft else p.wrongSoft).padding(20.dp)) {
            Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Icon(if (ok) Glyph.CHECK else Glyph.CROSS, if (ok) p.right else p.ink)
                Text(r.note ?: if (ok) "Yes" else "Not this time. It's", style = Type.strong, color = p.ink)
            }
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.phrase.rich.styled(p, stage.marks), style = Type.line.copy(fontSize = Type.head.fontSize), color = p.ink)
                    Text(c.phrase.english, style = Type.small, color = p.quiet)
                }
                if (stage.speech.hasVoice(stage.lang) != false) RoundButton(Glyph.SOUND, "Play", Color.Transparent, p.ink) { stage.say(c.phrase.text) }
            }
            BigButton("Continue", onClick = onNext)
        }
    }
}

// ---------------------------------------------------------------- After the lesson

@Composable
fun DoneScreen(app: Store, session: Session, onHome: () -> Unit) {
    val p = LocalPalette.current
    val lang = session.lesson.lang
    val s = app[lang]
    BackHandler(onBack = onHome)
    Column(Modifier.fillMaxSize().background(p.hue).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            Picture(session.lesson.chapter?.picture ?: "moon", p, Modifier.fillMaxWidth().height(200.dp))
            Spacer(Modifier.height(16.dp))
            val streak = s.streak(today())
            Text(if (streak > 1) "$streak days of ${lang.title}" else "That's today's ${lang.title}", style = Type.title, color = p.onHue)
            Spacer(Modifier.height(6.dp))
            val time = session.elapsed.toInt()
            Text("${time / 60} min ${time % 60} s", style = Type.body, color = p.onHue)
            Spacer(Modifier.height(20.dp))
            Skill.entries.forEach { skill ->
                val all = session.results.filter { it.first == skill }
                if (all.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(skill.title, Modifier.weight(1f), style = Type.strong, color = p.onHue)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        all.forEach { (_, ok) -> Box(Modifier.height(14.dp).widthIn(min = 14.dp).clip(RoundedCornerShape(7.dp)).background(if (ok) p.pop else Color.White.copy(alpha = 0.3f))) }
                    }
                    Text("${all.count { it.second }} of ${all.size}", Modifier.padding(start = 12.dp), style = Type.small, color = p.onHue)
                }
            }
            Spacer(Modifier.height(20.dp))
            val back = s.due(today() + 1)
            val missed = session.results.filter { !it.second }.groupingBy { it.first }.eachCount().maxByOrNull { it.value }?.key
            Text(
                buildString {
                    if (missed != null) append("${missed.title} gave you the most trouble, so expect more of it. ")
                    append(when (back) { 0 -> "Nothing is due tomorrow, so expect something new."; 1 -> "One phrase comes back tomorrow."; else -> "$back phrases come back tomorrow." })
                },
                style = Type.body, color = p.onHue,
            )
        }
        BigButton("Done", back = p.pop, front = DeepInk, onClick = onHome)
    }
}

@Composable
fun InLanguage(lang: Lang, dark: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPalette provides palette(lang, dark), content = content)
