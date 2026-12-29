package app.cinqpyat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Plays a written lesson, a real text or a review, saving every answer as it happens. */
@Composable
fun RunScreen(app: Store, run: Run, speech: Speech, tutor: Tutor, onDone: () -> Unit, onLeave: () -> Unit) {
    val s = app[run.lang]
    val p = LocalPalette.current
    var tick by remember(run) { mutableIntStateOf(run.at) }
    var asking by remember { mutableStateOf(false) }
    var since by remember(run) { mutableStateOf(System.nanoTime()) }
    val stage = remember(run) { Stage(run.lang, speech, app.stressMarks, beginner = s.level == Level.A1 && !s.heritage, strict = s.heritage) { false } }
    DisposableEffect(run) { onDispose { speech.stop() } }
    BackHandler { asking = true }

    fun settled() {
        if (run.done) { app.edit { s.complete(run, today()) }; onDone() }
        tick++
    }
    fun next() {
        speech.stop()
        run.next((System.nanoTime() - since) / 1e9f)
        since = System.nanoTime()
        settled()
    }

    val step = remember(tick) { run.step } ?: return
    val poster = step is Step.Cover
    Column(Modifier.fillMaxSize().background(if (poster) p.hue else p.paper).safeDrawingPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyph.CLOSE, "Leave", Color.Transparent, if (poster) p.onHue else p.ink) { asking = true }
            Box(
                Modifier.weight(1f).padding(horizontal = 12.dp).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (poster) Color.White.copy(alpha = 0.3f) else p.line).semantics { contentDescription = "Step ${run.at + 1} of ${run.steps.size}" },
            ) { Box(Modifier.fillMaxWidth((run.at / run.steps.size.toFloat()).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (poster) p.pop else p.hue)) }
        }
        Box(Modifier.weight(1f).widthIn(max = 600.dp)) {
            key(tick) {
                when (step) {
                    Step.Cover -> CoverStep(run, stage, ::next)
                    Step.Piece -> PieceStep(run, stage) { right -> right?.let { app.edit { s.understood(it, run.level, today(), if (run.listen) Skill.LISTEN else Skill.READ) } }; next() }
                    Step.Notice -> NoticeStep(run.lesson!!, stage, ::next)
                    is Step.Practice -> PracticeStep(
                        step, stage,
                        onSkip = { speech.stop(); run.without(step.exercise.way.skill); settled() },
                    ) { right, shaky, got ->
                        if (right != null && !step.again) {
                            app.edit { s.practised(step.exercise, step.hard, right, shaky, got, run.level, today()) }
                            run.results += step.exercise.way.skill to right
                            if (!right) run.retry(step.exercise)
                        }
                        next()
                    }
                    Step.Last -> LastStep(run, stage, tutor, onMark = { m -> run.mark = m; app.edit { s.marked(m, run.lesson!!.finish.skill, run.lang, run.level, today()) } }, ::next)
                    Step.Alone -> AloneStep(run, stage, ::next)
                    is Step.Answer -> AnswerStep(step.ask) { right ->
                        app.edit { s.understood(right, run.level, today()) }
                        run.results += Skill.READ to right
                        if (!right) run.gaps += step.ask.tests
                        next()
                    }
                    Step.Second -> SecondStep(run, stage, tutor, ::next)
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Stop here?") },
        text = { Text("Your answers so far are saved. This will start again next time.") },
        confirmButton = { TextButton({ asking = false }) { Text("Keep going") } },
        dismissButton = { TextButton({ asking = false; onLeave() }) { Text("Stop") } },
    )
}

@Composable
private fun Panel(color: Color = LocalPalette.current.soft, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color).padding(20.dp), Arrangement.spacedBy(8.dp), content = content)

// ---------------------------------------------------------------- Opening

@Composable
private fun CoverStep(run: Run, stage: Stage, onNext: () -> Unit) {
    val p = LocalPalette.current
    val w = run.lesson
    val r = run.reading
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Picture(w?.picture ?: "letter", p, Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1.4f).verticalScroll(rememberScrollState())) {
            if (r != null) Text("Real ${run.lang.title}, exactly as published", style = Type.small, color = p.onHue)
            Text((w?.title ?: r!!.article.title).shown(stage.marks), style = if (r == null) Type.giant else Type.phrase, color = p.onHue)
            Spacer(Modifier.height(6.dp))
            if (w != null) Text(w.english, style = Type.body, color = p.onHue)
            Spacer(Modifier.height(12.dp))
            Text(w?.canDo ?: r!!.before, style = Type.body, color = p.onHue)
            if (r != null) Text("By ${r.article.by}, ${r.article.source}, ${r.article.licence}", Modifier.padding(top = 10.dp), style = Type.small, color = p.onHue)
        }
        Spacer(Modifier.height(16.dp))
        BigButton(if (r != null) "Read it" else if (run.listen) "Listen" else "Read", back = p.pop, front = DeepInk, onClick = onNext)
    }
}

/** The piece, read or heard first without English, then one question about what was meant. */
@Composable
private fun PieceStep(run: Run, stage: Stage, onNext: (Boolean?) -> Unit) {
    val p = LocalPalette.current
    val w = run.lesson!!
    val voice = stage.speech.hasVoice(stage.lang) != false
    var picked by remember { mutableStateOf<String?>(null) }
    var english by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(!run.listen || !voice) }
    var playing by remember { mutableIntStateOf(-1) }
    val options = remember { (w.question.wrong + w.question.answer).shuffled() }
    val speakers = remember { w.piece.map { it.who }.filter { it.isNotBlank() }.distinct() }
    fun pitch(who: String) = when (speakers.indexOf(who)) { 0 -> 1.1f; 1 -> 0.86f; else -> 1f }
    fun play(from: Int) {
        if (from >= w.piece.size) { playing = -1; return }
        playing = from
        stage.say(w.piece[from].text, pitch = pitch(w.piece[from].who)) { play(from + 1) }
    }
    fun hush() { stage.speech.stop(); playing = -1 }
    LaunchedEffect(Unit) { if (!reading) play(0) }
    CardFrame(bottom = {
        // A listening piece read instead says nothing about listening.
        if (picked != null) BigButton("Continue") { onNext(if (run.listen && !voice) null else picked == w.question.answer) }
    }) {
        Text(w.setup, style = Type.body, color = p.quiet)
        Spacer(Modifier.height(16.dp))
        if (reading) w.piece.forEachIndexed { i, line ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (playing == i) p.soft else Color.Transparent)
                    .clickable(enabled = voice, onClickLabel = "Play this line") { playing = i; stage.say(line.text, pitch = pitch(line.who)) { playing = -1 } }.padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                if (line.who.isNotBlank()) Text(line.who.shown(stage.marks), style = Type.small, color = if (p.dark) p.pop else p.hue)
                Text(line.text.shown(stage.marks), style = Type.line, color = p.ink)
                if (english) Text(line.english, style = Type.small, color = p.quiet)
            }
        } else Panel {
            Text("Listen first, without reading.", style = Type.strong, color = p.ink)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundButton(if (playing >= 0) Glyph.STOP else Glyph.SOUND, if (playing >= 0) "Stop" else "Play", p.hue, p.onHue, 56.dp) { if (playing >= 0) hush() else play(0) }
                Text(if (playing >= 0) "Line ${playing + 1} of ${w.piece.size}" else "Play it again", style = Type.body, color = p.ink)
            }
        }
        Row {
            if (!reading) QuietButton("Show the text", color = p.ink) { reading = true }
            else {
                if (voice) QuietButton(if (playing >= 0) "Stop" else "Play it", color = p.ink) { if (playing >= 0) hush() else play(0) }
                QuietButton(if (english) "Hide English" else "Show English", color = p.ink) { english = !english }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(w.question.ask, style = Type.head, color = p.ink)
        Spacer(Modifier.height(8.dp))
        options.forEach { o -> Choice(o, picked, w.question.answer, false) { hush(); picked = o; reading = true } }
    }
}

@Composable
private fun NoticeStep(w: Written, stage: Stage, onNext: () -> Unit) {
    val p = LocalPalette.current
    CardFrame(bottom = { BigButton("Got it", onClick = onNext) }) {
        Text(w.pattern.name, style = Type.title, color = p.ink)
        Spacer(Modifier.height(10.dp))
        Text(w.pattern.explain.shown(stage.marks), style = Type.body, color = p.ink)
        Spacer(Modifier.height(18.dp))
        Panel { w.pattern.quotes.forEach { Text(it.shown(stage.marks), style = Type.phrase.copy(fontSize = Type.head.fontSize * 1.1f, lineHeight = Type.title.lineHeight), color = p.ink) } }
        if (w.pattern.trap.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Text("Watch out", style = Type.strong, color = p.ink)
            Text(w.pattern.trap.shown(stage.marks), style = Type.body, color = p.ink)
        }
        Spacer(Modifier.height(22.dp))
        Text("Phrases to keep", style = Type.head, color = p.ink)
        w.phrases.forEach { Phrase(it, stage) }
    }
}

@Composable
private fun Phrase(it: Point, stage: Stage) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(it.text.shown(stage.marks), style = Type.line, color = p.ink)
            Text(it.english, style = Type.small, color = p.quiet)
        }
        if (stage.speech.hasVoice(stage.lang) != false) RoundButton(Glyph.SOUND, "Play ${it.text.spoken()}", Color.Transparent, p.ink) { stage.say(it.text) }
    }
}

// ---------------------------------------------------------------- Exercises

/** [onDone] gets null when the learner's answer may be right too, so it counts for nothing either way. */
@Composable
fun PracticeStep(step: Step.Practice, stage: Stage, onSkip: () -> Unit, onDone: (right: Boolean?, shaky: Boolean, got: String) -> Unit) {
    val p = LocalPalette.current
    val e = step.exercise
    var result by remember { mutableStateOf<Outcome?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var hinted by remember { mutableStateOf(false) }
    val options = remember { if (e.way == Way.BUILD) e.answer.tiles().shuffled(Random(e.answer.hashCode())) else e.options.shuffled() }
    val typing = e.way == Way.FILL || e.way == Way.REWRITE || e.way == Way.HEAR

    fun settle(r: Outcome) { result = r; if (e.way != Way.HEAR) stage.auto(whole(e)) }
    fun check() {
        val got = typed.trim()
        // Leaving the gap's whole sentence in is not a mistake.
        val v = listOf(e.answer, whole(e)).map { Grader.typed(got, it, stage.lang, stage.strict) }.minBy { it.ordinal }
        settle(when (v) {
            Verdict.RIGHT -> Outcome(v)
            Verdict.CLOSE -> Outcome(v, "Nearly. Check the spelling:", got)
            Verdict.WRONG -> Outcome(v, if (got.isEmpty()) "It's" else "You wrote “$got”. Expected:", got)
        })
    }
    LaunchedEffect(Unit) { if (e.way == Way.HEAR) stage.say(e.answer) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)) {
            val tag = if (step.again) "Once more" else if (step.hard != null) "This one was hard before" else null
            if (tag != null) Text(tag, Modifier.padding(bottom = 4.dp), style = Type.small, color = p.quiet)
            Text(e.way.ask, style = Type.head, color = p.ink)
            Spacer(Modifier.height(16.dp))
            when (e.way) {
                Way.HEAR -> { Listen(e.answer, stage); if (hinted || result != null) Text(e.prompt, Modifier.padding(top = 10.dp), style = Type.body, color = p.quiet) }
                Way.FILL -> Text(gap(e, typed, result != null, p, stage.marks), style = Type.phrase.copy(fontSize = Type.title.fontSize * 0.85f, lineHeight = Type.title.lineHeight), color = p.ink)
                else -> Text(e.prompt.shown(stage.marks), style = Type.title.copy(fontSize = Type.head.fontSize * 1.1f), color = p.ink)
            }
            Spacer(Modifier.height(20.dp))
            when (e.way) {
                Way.CHOOSE -> options.forEach { o ->
                    Choice(o.shown(stage.marks), picked, e.answer.shown(stage.marks), true) {
                        picked = o.shown(stage.marks)
                        settle(if (o == e.answer) Outcome(Verdict.RIGHT) else Outcome(Verdict.WRONG, given = o))
                    }
                }
                Way.BUILD -> Tiles(options, stage, result != null) { made ->
                    settle(if (Grader.words(made, stage.lang) == Grader.words(e.answer, stage.lang)) Outcome(Verdict.RIGHT) else Outcome(Verdict.WRONG, "You wrote “${made.shown(stage.marks)}”. Expected:", made))
                }
                Way.SAY -> if (result == null) Speak(e.answer, stage) { settle(it) }
                Way.REWRITE, Way.HEAR -> Field(typed, result != null)
                Way.FILL -> {}
            }
            if (hinted && result == null && e.hint.isNotBlank()) Text(e.hint.shown(stage.marks), Modifier.padding(top = 14.dp), style = Type.body, color = p.ink)
        }
        val r = result
        if (r != null) {
            val ok = r.verdict != Verdict.WRONG
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(if (ok) p.rightSoft else p.wrongSoft).padding(20.dp), Arrangement.spacedBy(8.dp)) {
                Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Icon(if (ok) Glyph.CHECK else Glyph.CROSS, if (ok) p.right else p.ink)
                    Text(r.note?.shown(stage.marks) ?: if (ok) "Yes" else "Not this time. It's", style = Type.strong, color = p.ink)
                }
                Text(e.answer.shown(stage.marks), style = Type.line.copy(fontSize = Type.head.fontSize), color = p.ink)
                if (e.why.isNotBlank()) Text(e.why.shown(stage.marks), style = Type.small, color = p.ink)
                BigButton("Continue") { onDone(ok, hinted || r.verdict == Verdict.CLOSE, r.given.orEmpty()) }
                // The AI allows for one answer; the language may allow for more.
                if (!ok && (e.way == Way.REWRITE || e.way == Way.BUILD) && !r.given.isNullOrBlank()) QuietButton("Mine may be right too. Don't count it", Modifier.fillMaxWidth(), color = p.ink) { onDone(null, false, "") }
            }
        } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val canHint = !hinted && (e.hint.isNotBlank() || e.way == Way.HEAR)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (canHint) QuietButton("Hint", Modifier.weight(1f), color = p.ink) { hinted = true }
                when {
                    typing && typed.isBlank() && (hinted || !canHint) -> QuietButton("Show me", Modifier.weight(1f)) { settle(Outcome(Verdict.WRONG, "It's")) }
                    e.way == Way.HEAR || e.way == Way.SAY -> QuietButton(if (e.way == Way.SAY) "Can't speak now" else "Can't listen now", Modifier.weight(1f), onClick = onSkip)
                }
                if (typing) BigButton("Check", Modifier.weight(1f), enabled = typed.isNotBlank(), onClick = ::check)
            }
            if (typing) Keyboard(stage.lang, typed, spaces = true) { typed = it }
        }
    }
}

private val GAP = Regex("_{2,}")
private fun gap(e: Exercise, typed: String, done: Boolean, p: Palette, marks: Boolean) = buildAnnotatedString {
    val at = GAP.find(e.prompt)?.range ?: return@buildAnnotatedString append(e.prompt)
    append(e.prompt.substring(0, at.first).shown(marks))
    pushStyle(if (done) SpanStyle(background = p.pop, color = DeepInk) else SpanStyle(color = if (p.dark) p.pop else p.hue, textDecoration = TextDecoration.Underline))
    append(if (done) e.answer.shown(marks) else typed.ifEmpty { " ".repeat(8) })
    pop()
    append(e.prompt.substring(at.last + 1).shown(marks))
}
/** The full sentence, for playing aloud: a gap's answer in its place, without the English in brackets. */
private fun whole(e: Exercise) = if (GAP.containsMatchIn(e.prompt) && e.way == Way.FILL) e.prompt.replace(GAP, e.answer).substringBeforeLast(" (") else e.answer

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tiles(words: List<String>, stage: Stage, done: Boolean, onMade: (String) -> Unit) {
    val p = LocalPalette.current
    val placed = remember { mutableStateListOf<Int>() }
    @Composable fun tile(i: Int, ghost: Boolean, onTap: () -> Unit) = Box(
        Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(12.dp)).background(if (ghost) p.line else p.card)
            .border(1.5.dp, p.line, RoundedCornerShape(12.dp)).clickable(enabled = !done && !ghost, role = Role.Button, onClick = onTap).padding(horizontal = 14.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Text(words[i].shown(stage.marks), Modifier.alpha(if (ghost) 0f else 1f), style = Type.line, color = p.ink) }
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(16.dp)).background(p.soft).padding(12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp),
    ) { placed.toList().forEach { i -> tile(i, false) { placed.remove(i) } } }
    if (!done) {
        Spacer(Modifier.height(18.dp))
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { words.indices.forEach { i -> tile(i, i in placed) { placed.add(i) } } }
        Spacer(Modifier.height(18.dp))
        BigButton("Check", enabled = placed.size == words.size) { onMade(placed.joinToString(" ") { words[it] }) }
    }
}

// ---------------------------------------------------------------- The finish

/** Writing: answer, hints, fix it, then the mark. Speaking: repeat the phrases, then answer, then the mark. */
@Composable
private fun LastStep(run: Run, stage: Stage, tutor: Tutor, onMark: (Mark) -> Unit, onNext: () -> Unit) {
    val f = run.lesson!!.finish
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val writing = f.skill == Skill.WRITE
    // Speaking starts by repeating; writing goes straight in.
    var warm by remember { mutableStateOf(!writing && stage.speech.hasVoice(stage.lang) != false) }
    var text by remember { mutableStateOf(run.mine) }
    var phone by remember { mutableStateOf(false) }
    var given by remember { mutableIntStateOf(0) }
    var hints by remember { mutableStateOf<List<Hint>?>(null) }
    var mark by remember { mutableStateOf(run.mark) }
    var busy by remember { mutableStateOf<String?>(null) }
    var alone by remember { mutableStateOf(false) } // no help to be had: compare with the model instead
    // With Gemini to listen, a recording; without, the phone's own speech recogniser.
    var typed by remember { mutableStateOf(writing || !tutor.ready) }
    var take by remember { mutableStateOf<Take?>(null) }
    var unheard by remember { mutableStateOf(false) }
    if (warm) return CardFrame(bottom = { BigButton("I've said them") { stage.speech.stop(); warm = false } }) {
        Text("Say these aloud first", style = Type.title, color = p.ink)
        Spacer(Modifier.height(8.dp))
        Text("Play each one and copy it. You'll need them next.", style = Type.body, color = p.ink)
        Spacer(Modifier.height(16.dp))
        run.lesson.phrases.forEach { Phrase(it, stage) }
    }
    mark?.let { return MarkView(run, it, stage, onNext) }

    fun ask(what: String, work: suspend () -> Boolean) { busy = what; scope.launch { if (!work()) alone = true; busy = null } }
    fun send(take: Take) = ask("Listening to it…") {
        val m = tutor.mark(run.lang, run.level, f, "", take)
        when {
            m == null -> false
            m.voice?.heard.isNullOrBlank() -> { unheard = true; true }
            else -> { run.mine = m.voice.heard; onMark(m); mark = m; true }
        }
    }
    fun grade() { run.mine = text.trim(); ask("Marking it…") { tutor.mark(run.lang, run.level, f, run.mine)?.also { onMark(it); mark = it } != null } }
    fun check() {
        run.mine = text.trim()
        if (!tutor.ready) { alone = true; return }
        ask("Looking for what to fix…") { tutor.hints(run.lang, run.level, f, run.mine)?.also { hints = it } != null }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)) {
            Text(if (writing) "Now write it" else "Now say it", style = Type.title, color = p.ink)
            Spacer(Modifier.height(8.dp))
            Text(f.task, style = Type.body, color = p.ink)
            Spacer(Modifier.height(10.dp))
            f.must.forEach { Text("•  $it", style = Type.body, color = p.ink) }
            Spacer(Modifier.height(12.dp))
            f.hints.take(given).forEach { Text(it.shown(stage.marks), Modifier.padding(vertical = 4.dp), style = Type.body, color = p.quiet) }
            if (given < f.hints.size && hints == null && !alone) QuietButton(if (given == 0) "Give me a hint" else "Another hint", color = p.ink) { given++ }
            hints?.let { list ->
                Panel(p.wrongSoft) {
                    Text(if (list.isEmpty()) "Nothing to fix. Change anything you like, then get your score." else "Fix what you can, then get your score", style = Type.strong, color = p.ink)
                    list.forEach { h -> Text(if (h.where.isBlank()) h.hint else "“${h.where}”: ${h.hint}", style = Type.body, color = p.ink) }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (writing) {
                if (phone) BasicTextField(
                    text, { text = it.take(2000) }, Modifier.fillMaxWidth().semantics { contentDescription = "Your answer" }, textStyle = Type.line.copy(color = p.ink), cursorBrush = SolidColor(p.ink), enabled = busy == null,
                    decorationBox = { field -> Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(16.dp)).background(p.card).border(1.5.dp, p.hue, RoundedCornerShape(16.dp)).padding(16.dp)) { field() } },
                ) else Field(text, alone || busy != null)
                if (!alone) QuietButton(if (phone) "Use the app's keyboard" else "Use my phone's keyboard", color = p.quiet) { phone = !phone }
            } else if (!alone && !typed) Record(take, unheard, stage, busy != null, { take = it; unheard = false }) { typed = true }
            else if (!alone) Talk(text, stage, busy != null, { text = it }) { alone = true }
            if (alone) {
                Spacer(Modifier.height(12.dp))
                Text("No feedback right now, so compare with one good answer:", style = Type.small, color = p.quiet)
                Spacer(Modifier.height(8.dp))
                Panel { Text(f.model.shown(stage.marks), style = Type.line, color = p.ink); Text(f.modelEnglish, style = Type.small, color = p.quiet) }
                Listen(f.model, stage)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val b = busy
            when {
                b != null -> Text(b, Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = p.ink)
                alone -> BigButton("Continue") { run.mine = text.trim(); onNext() }
                writing && hints == null -> BigButton("Check it", enabled = text.isNotBlank(), onClick = ::check)
                writing -> BigButton("Get my score", enabled = text.isNotBlank(), onClick = ::grade)
                !typed -> BigButton("Get my score", enabled = take != null && !unheard) { take?.let { stage.speech.stop(); send(it) } }
                else -> BigButton("Get my score", enabled = text.isNotBlank()) { if (tutor.ready) grade() else alone = true }
            }
        }
        if (writing && !phone && !alone && busy == null) Keyboard(stage.lang, text, spaces = true, marks = true) { text = it.take(2000) }
    }
}

/** One recording, which can be played back and made again before it is sent. */
@Composable
private fun Record(take: Take?, unheard: Boolean, stage: Stage, busy: Boolean, onTake: (Take?) -> Unit, onDeaf: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var live by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    fun start() {
        live = true; note = null
        onTake(null)
        stage.speech.record { t ->
            live = false
            when {
                t == null -> onDeaf()
                t.seconds < 1 -> note = "That was too short. Tap and try again."
                else -> { if (t.quiet) note = "That was very quiet. Listen to it, or record it again closer to the phone."; onTake(t) }
            }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) start() else onDeaf() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(if (live) Glyph.STOP else Glyph.MIC, if (live) "Stop" else "Record", if (live) p.pop else p.hue, if (live) DeepInk else p.onHue, 88.dp) {
            when {
                busy -> {}
                live -> stage.speech.recorded()
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> start()
                else -> ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        val said = when {
            live -> "Recording. Tap when you've finished."
            unheard -> "There were no words I could make out, so there's no score. Record it again."
            note != null -> note!!
            take != null -> "${take.seconds} seconds recorded. Tap to do it again."
            else -> "Tap, then speak for up to a minute"
        }
        Text(said, Modifier.padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = p.ink, textAlign = TextAlign.Center)
        if (take != null && !live && !busy) QuietButton("Hear yourself", color = p.ink) { stage.speech.play(take) }
        Text("Your recording goes to Gemini to be marked. The app doesn't keep it.", style = Type.small, color = p.quiet, textAlign = TextAlign.Center)
    }
}

/** Speak in as many goes as it takes; what was heard builds up below. */
@Composable
private fun Talk(text: String, stage: Stage, busy: Boolean, onText: (String) -> Unit, onDeaf: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var live by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    fun listen() {
        live = true; note = null
        stage.speech.listen(stage.lang) { h ->
            live = false
            when (h) {
                is Hearing.Words -> onText("$text ${h.guesses.first()}".trim())
                Hearing.Nothing -> note = "I didn't catch that. Tap and try again."
                Hearing.Unavailable -> onDeaf()
            }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) listen() else onDeaf() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(if (live) Glyph.STOP else Glyph.MIC, if (live) "Stop" else "Speak", if (live) p.pop else p.hue, if (live) DeepInk else p.onHue, 88.dp) {
            when {
                busy -> {}
                live -> { stage.speech.stop(); live = false }
                !stage.speech.canHear(stage.lang) -> onDeaf()
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
                else -> ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        Text(if (live) "Listening…" else note ?: if (text.isBlank()) "Tap, then speak" else "Tap to add more", Modifier.padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Type.body, color = p.ink, textAlign = TextAlign.Center)
        if (text.isNotBlank()) {
            Panel { Text("What I heard", style = Type.small, color = p.quiet); Text(text, style = Type.line, color = p.ink) }
            if (!busy && !live) QuietButton("Start over", color = p.ink) { onText("") }
        }
    }
}

@Composable
private fun MarkView(run: Run, m: Mark, stage: Stage, onNext: () -> Unit) {
    val p = LocalPalette.current
    val f = run.lesson!!.finish
    CardFrame(bottom = { BigButton("Continue", onClick = onNext) }) {
        Text("${m.score} out of 100", style = Type.giant, color = p.ink)
        Spacer(Modifier.height(8.dp))
        val v = m.voice
        (listOf("Did the task" to m.task, "Grammar" to m.grammar, "Vocabulary" to m.vocabulary) + if (v == null) emptyList() else listOf("Pronunciation" to v.pronunciation, "Fluency" to v.fluency)).forEach { (name, n) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(0.4f), style = Type.small, color = p.ink)
                Box(Modifier.weight(0.5f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(p.line)) { Box(Modifier.fillMaxWidth(n / 100f).fillMaxHeight().background(p.hue)) }
                Text("$n", Modifier.weight(0.1f).padding(start = 8.dp), style = Type.small, color = p.ink)
            }
        }
        if (m.good.isNotBlank()) { Spacer(Modifier.height(14.dp)); Text(m.good, style = Type.body, color = p.ink) }
        if (v != null) {
            Spacer(Modifier.height(14.dp))
            Panel { Text("What I heard", style = Type.small, color = p.quiet); Text(v.heard, style = Type.line, color = p.ink) }
            if (v.sounds.isNotEmpty() || v.tip.isNotBlank()) {
                Spacer(Modifier.height(18.dp))
                Text("How it sounded", style = Type.head, color = p.ink)
                v.sounds.forEach { x ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        if (x.word.isNotBlank()) { Text(x.word, style = Type.line, color = p.ink); Listen(x.word, stage) }
                        Text(x.note, style = Type.small, color = p.quiet)
                    }
                }
                if (v.tip.isNotBlank()) Text(v.tip, style = Type.body, color = p.ink)
            }
        }
        if (m.fixes.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("To fix", style = Type.head, color = p.ink)
            m.fixes.forEach { x ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (x.wrong.isNotBlank()) Text(x.wrong, style = Type.line.copy(textDecoration = TextDecoration.LineThrough), color = p.quiet)
                    Text(x.right, style = Type.line, color = p.ink)
                    Text(x.why, style = Type.small, color = p.quiet)
                }
            }
        }
        if (m.natural.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text("Your answer, corrected", style = Type.head, color = p.ink)
            Spacer(Modifier.height(8.dp))
            Panel { Text(m.natural, style = Type.line, color = p.ink) }
            Listen(m.natural, stage)
        }
        Spacer(Modifier.height(12.dp))
        Text("Another good answer", style = Type.head, color = p.ink)
        Spacer(Modifier.height(8.dp))
        Panel { Text(f.model.shown(stage.marks), style = Type.line, color = p.ink); Text(f.modelEnglish, style = Type.small, color = p.quiet) }
    }
}

// ---------------------------------------------------------------- Real texts

/** The text on its own. A tapped word shows its meaning if there is one, and is remembered either way. */
@Composable
private fun AloneStep(run: Run, stage: Stage, onNext: () -> Unit) {
    val p = LocalPalette.current
    val r = run.reading!!
    val links = LocalUriHandler.current
    var shown by remember { mutableStateOf<Pair<String, String?>?>(null) }
    val tapped = remember { mutableStateListOf<String>().apply { addAll(run.looked.keys) } }
    CardFrame(bottom = {
        Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            val s = shown
            if (s == null) Text("Try it without help. Tap a word only if you need it.", style = Type.small, color = p.quiet)
            else {
                Text(s.first, style = Type.line, color = p.ink)
                Text(s.second ?: "Noted. You'll get its meaning after reading.", style = Type.small, color = p.quiet)
            }
        }
        Spacer(Modifier.height(8.dp))
        BigButton("I've read it", onClick = onNext)
    }) {
        r.article.paragraphs.forEach { text ->
            val glossed = remember { r.glossary.mapNotNull { g -> text.replace('’', '\'').indexOf(g.text.replace('’', '\'')).takeIf { it >= 0 }?.let { it until it + g.text.length to g } } }
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            Text(
                buildAnnotatedString {
                    append(text)
                    tapped.forEach { t -> Regex("(?<!\\p{L})" + Regex.escape(t) + "(?!\\p{L})").findAll(text).forEach { addStyle(SpanStyle(background = p.pop, color = DeepInk), it.range.first, it.range.last + 1) } }
                },
                Modifier.padding(vertical = 8.dp).pointerInput(text) {
                    detectTapGestures { at ->
                        val i = layout?.getOffsetForPosition(at) ?: return@detectTapGestures
                        val g = glossed.filter { i in it.first }.minByOrNull { it.second.text.length }?.second
                        val word = g?.text ?: Regex("\\p{L}+").findAll(text).firstOrNull { i in it.range.first..it.range.last + 1 }?.value ?: return@detectTapGestures
                        shown = word to g?.english
                        if (word !in run.looked) { run.looked[word] = g?.english; tapped += word }
                    }
                },
                style = Type.line.copy(lineHeight = Type.phrase.lineHeight * 0.8f), color = p.ink, onTextLayout = { layout = it },
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("By ${r.article.by}, ${r.article.source}, ${r.article.licence}. The opening of the article, unchanged.", style = Type.small, color = p.quiet)
        QuietButton("Open the original", color = p.ink) { runCatching { links.openUri(r.article.link) } }
    }
}

@Composable
private fun AnswerStep(a: Ask, onNext: (Boolean) -> Unit) {
    val p = LocalPalette.current
    var picked by remember { mutableStateOf<String?>(null) }
    val options = remember { (a.question.wrong + a.question.answer).shuffled() }
    CardFrame(bottom = { if (picked != null) BigButton("Continue") { onNext(picked == a.question.answer) } }) {
        Text("What did you understand?", style = Type.small, color = p.quiet)
        Spacer(Modifier.height(8.dp))
        Text(a.question.ask, style = Type.head, color = p.ink)
        Spacer(Modifier.height(12.dp))
        options.forEach { o -> Choice(o, picked, a.question.answer, false) { picked = o } }
        if (picked != null) {
            Spacer(Modifier.height(16.dp))
            Panel {
                Text("The text says", style = Type.small, color = p.quiet)
                Text(a.evidence, style = Type.line, color = p.ink)
                if (a.tests.isNotBlank()) Text("What it takes: ${a.tests}", style = Type.body, color = p.ink)
            }
        }
    }
}

/** What was missing, then the hard sentences again with help. */
@Composable
private fun SecondStep(run: Run, stage: Stage, tutor: Tutor, onNext: () -> Unit) {
    val p = LocalPalette.current
    val r = run.reading!!
    val meanings = remember { mutableStateMapOf<String, String?>().apply { putAll(run.looked) } }
    LaunchedEffect(Unit) {
        val unknown = run.looked.filterValues { it == null }.keys.take(20)
        if (unknown.isNotEmpty()) tutor.explain(r.article, unknown)?.forEach { g -> if (g.text in run.looked) { run.looked[g.text] = g.english; meanings[g.text] = g.english } }
    }
    CardFrame(bottom = { BigButton("Finish", onClick = onNext) }) {
        Text("What you were missing", style = Type.title, color = p.ink)
        Spacer(Modifier.height(8.dp))
        if (run.gaps.isEmpty() && meanings.isEmpty()) Text("You looked nothing up and got every question right. These were the hardest sentences:", style = Type.body, color = p.ink)
        run.gaps.forEach { Text("•  $it", Modifier.padding(vertical = 3.dp), style = Type.body, color = p.ink) }
        if (meanings.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Panel {
                run.looked.keys.forEach { w -> Row { Text(w, Modifier.weight(1f), style = Type.line, color = p.ink); Text(meanings[w] ?: "…", Modifier.weight(1f), style = Type.body, color = p.ink) } }
                Text("These words will come back in Review.", style = Type.small, color = p.quiet)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Read these again", style = Type.head, color = p.ink)
        r.again.forEach { a ->
            var open by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(a.quote, style = Type.line, color = p.ink)
                if (!open) QuietButton("Explain it", color = p.ink) { open = true }
                else Panel {
                    Text(a.plain, style = Type.body, color = p.ink)
                    Text(a.how, style = Type.body, color = p.ink)
                    if (a.practise.isNotBlank()) { Text("The same pattern: ${a.practise}", style = Type.line, color = p.ink); Text(a.practiseEnglish, style = Type.small, color = p.quiet) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- After it

@Composable
fun RunDoneScreen(app: Store, run: Run, onHome: () -> Unit) {
    val p = LocalPalette.current
    val s = app[run.lang]
    BackHandler(onBack = onHome)
    Column(Modifier.fillMaxSize().background(p.hue).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            Picture(run.lesson?.picture ?: if (run.reading != null) "letter" else "moon", p, Modifier.fillMaxWidth().height(180.dp))
            Spacer(Modifier.height(16.dp))
            val today = (s.seconds[today()] ?: 0) / 60
            Text(if (today >= app.goal) "That's today's goal" else "$today of ${app.goal} minutes today", style = Type.title, color = p.onHue)
            val streak = s.streak(today())
            if (streak > 1) Text("$streak days in a row", style = Type.body, color = p.onHue)
            Spacer(Modifier.height(18.dp))
            run.score?.let { Text(if (run.mark != null) "This lesson: $it out of 100" else "Right first time: ${run.results.count { r -> r.second }} of ${run.results.size}", style = Type.strong, color = p.onHue) }
            run.lesson?.let { w ->
                Text(if ((run.score ?: 100) >= PASS) w.canDo else "“${w.pattern.name}” isn't steady yet, so another lesson will come back to it.", Modifier.padding(top = 6.dp), style = Type.body, color = p.onHue)
            }
            Spacer(Modifier.height(14.dp))
            val back = s.hard.values.count { it.due <= today() + 1 }
            Text(when (back) { 0 -> "Nothing hard is due tomorrow."; 1 -> "One hard item comes back tomorrow."; else -> "$back hard items are ready to review tomorrow." }, style = Type.body, color = p.onHue)
        }
        BigButton("Done", back = p.pop, front = DeepInk, onClick = onHome)
    }
}
