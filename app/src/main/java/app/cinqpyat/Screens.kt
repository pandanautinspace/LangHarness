package app.cinqpyat

import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import java.util.Locale

enum class Tab(val title: String) { TODAY("Today"), CHAPTERS("Chapters"), YOU("You") }

@Composable
private fun clock(s: LangState): String {
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "H:mm" else "h:mm a"
    return java.time.LocalTime.of(s.hour, s.minute).format(java.time.format.DateTimeFormatter.ofPattern(pattern))
}

/** Choose languages and times. The level check waits until the first lesson. */
@Composable
fun Welcome(app: Store, account: Account = Account(), onStart: () -> Unit) {
    app.version
    val dark = isSystemInDarkTheme()
    val p = palette(Lang.FR, dark)
    Column(Modifier.fillMaxSize().background(p.paper).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(32.dp))
            Text("Five minutes a day, in each language you choose", style = Type.title, color = p.ink)
            Spacer(Modifier.height(10.dp))
            Text("Every lesson has you read, listen, speak and write. Pick a time and a reminder will bring you back.", style = Type.body, color = p.ink)
            Spacer(Modifier.height(24.dp))
            Lang.entries.forEach { lang -> InLanguage(lang, dark) { LanguageRow(app, lang) } ; Spacer(Modifier.height(14.dp)) }
            if (account.available && account.name == null) QuietButton(if (account.busy) "Signing in…" else "Used this before? Sign in to bring your progress back", color = p.ink, onClick = account.signIn)
            else if (account.busy) Text("Looking for your progress…", style = Type.small, color = p.quiet)
            account.problem?.let { Text(it, style = Type.small, color = p.ink) }
        }
        InLanguage(Lang.FR, dark) {
            BigButton("Start", Modifier.padding(20.dp).widthIn(max = 520.dp), enabled = Lang.entries.any { app[it].on }, onClick = onStart)
        }
    }
}

@Composable
private fun LanguageRow(app: Store, lang: Lang) {
    val p = LocalPalette.current
    val s = app[lang]
    val back = if (s.on) p.hue else p.card
    val front = if (s.on) p.onHue else p.ink
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(back).border(1.5.dp, if (s.on) p.hue else p.line, RoundedCornerShape(24.dp)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(lang.native, style = Type.phrase, color = front)
                Text(lang.title, style = Type.small, color = front.copy(alpha = 0.85f))
            }
            LangSwitch(app, lang)
        }
        if (s.on) TimeButton(app, lang, front)
    }
}

@Composable
private fun LangSwitch(app: Store, lang: Lang) {
    val p = LocalPalette.current
    Switch(
        app[lang].on, { on -> app.edit { app[lang].on = on } }, Modifier.semantics { contentDescription = "Learn ${lang.title}" },
        colors = SwitchDefaults.colors(checkedTrackColor = p.pop, checkedThumbColor = DeepInk, checkedBorderColor = p.pop),
    )
}

@Composable
private fun TimeButton(app: Store, lang: Lang, color: Color) {
    val context = LocalContext.current
    val s = app[lang]
    Row(
        Modifier.padding(top = 8.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) {
            TimePickerDialog(context, { _, h, m -> app.edit { s.hour = h; s.minute = m } }, s.hour, s.minute, DateFormat.is24HourFormat(context)).show()
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Remind me at ", style = Type.body, color = color)
        Text(clock(s), style = Type.strong.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline), color = color)
    }
}

@Composable
fun MainScreen(
    app: Store, courses: Map<Lang, Course>, speech: Speech, canNotify: Boolean, tab: Tab, onTab: (Tab) -> Unit,
    onLesson: (Lang, Chapter?) -> Unit, onPlacement: (Lang) -> Unit, onAllowNotify: () -> Unit,
    account: Account = Account(),
) {
    app.version
    val dark = isSystemInDarkTheme()
    val base = palette(Lang.FR, dark).let { if (dark) it.copy(paper = Color(0xFF111217), card = Color(0xFF1D1F27), ink = Color(0xFFF1F1F5)) else it.copy(paper = Color(0xFFF6F6F9), ink = Color(0xFF16171D)) }
    if (tab != Tab.TODAY) BackHandler { onTab(Tab.TODAY) }
    Column(Modifier.fillMaxSize().background(base.paper).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides base) {
            Box(Modifier.weight(1f).widthIn(max = 600.dp)) {
                when (tab) {
                    Tab.TODAY -> Today(app, courses, speech, dark, canNotify, onLesson, onAllowNotify)
                    Tab.CHAPTERS -> Chapters(app, courses, dark, onLesson)
                    Tab.YOU -> You(app, dark, account, onPlacement)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 600.dp)) {
                Tab.entries.forEach { t ->
                    val here = t == tab
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(if (here) base.ink else Color.Transparent)
                            .clickable(role = Role.Tab) { onTab(t) }.semantics { selected = here },
                        Alignment.Center,
                    ) { Text(t.title, style = Type.strong, color = if (here) base.paper else base.ink) }
                }
            }
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), content = content)

@Composable
private fun Today(
    app: Store, courses: Map<Lang, Course>, speech: Speech, dark: Boolean, canNotify: Boolean,
    onLesson: (Lang, Chapter?) -> Unit, onAllowNotify: () -> Unit,
) = Page {
    val p = LocalPalette.current
    val context = LocalContext.current
    val active = Lang.entries.filter { app[it].on }
    if (active.isEmpty()) Text("Both languages are switched off. Turn one on under You.", style = Type.body, color = p.ink)
    // Whatever is still to do comes first, in the order of the day.
    active.sortedWith(compareBy({ today() in app[it].days }, { app[it].hour * 60 + app[it].minute }))
        .forEach { lang -> InLanguage(lang, dark) { Poster(app[lang], courses.getValue(lang)) { onLesson(lang, null) } } }
    if (active.isNotEmpty() && !canNotify) Notice("Reminders are blocked, so nothing will bring you back tomorrow.", "Allow notifications", onAllowNotify)
    active.filter { speech.hasVoice(it) == false }.forEach { lang ->
        Notice("This phone has no ${lang.title} voice yet, so listening exercises are off.", "Install a voice") {
            try { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
            catch (_: android.content.ActivityNotFoundException) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }
}

@Composable
private fun Notice(text: String, action: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.wrongSoft).padding(18.dp)) {
        Text(text, style = Type.body, color = p.ink)
        QuietButton(action, color = p.ink, onClick = onClick)
    }
}

@Composable
private fun Poster(s: LangState, course: Course, onStart: () -> Unit) {
    val p = LocalPalette.current
    val planner = remember(course) { Planner(course) }
    val done = today() in s.days
    val review = s.placed && planner.isReview(s, today())
    val chapter = if (review) null else planner.nextChapter(s)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(p.hue).clickable(role = Role.Button, onClick = onStart).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(course.lang.native, Modifier.weight(1f), style = Type.line, color = p.onHue)
            Text(if (!s.placed) "Level check first" else if (chapter?.personal == true) "Written for you" else s.level.name, style = Type.small, color = p.onHue)
        }
        Picture(if (!s.placed) "signpost" else chapter?.picture ?: "book", p, Modifier.fillMaxWidth().height(150.dp).padding(vertical = 8.dp))
        Text(
            when {
                !s.placed -> "Find your level"
                chapter == null -> "Bring back what's fading"
                else -> chapter.title
            },
            style = Type.title, color = p.onHue,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Week(s, Modifier.weight(1f))
            Text(
                if (done) "Done. One more?" else if (s.placed) "Start, 5 min" else "Start, 2 min",
                Modifier.clip(RoundedCornerShape(14.dp)).background(if (done) Color.White.copy(alpha = 0.18f) else p.pop).padding(horizontal = 16.dp, vertical = 12.dp),
                style = Type.strong, color = if (done) p.onHue else DeepInk,
            )
        }
    }
}

/** The last seven days, today on the right. */
@Composable
private fun Week(s: LangState, modifier: Modifier) {
    val p = LocalPalette.current
    val hits = (0..6).count { today() - it in s.days }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = "$hits of the last 7 days" }, Arrangement.spacedBy(5.dp)) {
        for (ago in 6 downTo 0) {
            val day = today() - ago
            val on = day in s.days
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(if (on) p.pop else Color.White.copy(alpha = 0.2f))
                    .then(if (ago == 0) Modifier.border(1.5.dp, p.onHue, CircleShape) else Modifier),
                Alignment.Center,
            ) { Text(LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(DayStyle.NARROW, Locale.ENGLISH), style = Type.small.copy(fontSize = Type.small.fontSize * 0.75f), color = if (on) DeepInk else p.onHue) }
        }
    }
}

@Composable
private fun Chapters(app: Store, courses: Map<Lang, Course>, dark: Boolean, onLesson: (Lang, Chapter?) -> Unit) {
    val base = LocalPalette.current
    val active = Lang.entries.filter { app[it].on }
    var chosen by remember { mutableStateOf(active.firstOrNull()) }
    val lang = chosen ?: return Page { Text("Turn on a language under You.", style = Type.body, color = base.ink) }
    val s = app[lang]
    val next = remember(app.version, lang) { Planner(courses.getValue(lang)).nextChapter(s) }
    Page {
        if (active.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            active.forEach { l ->
                val here = l == lang
                val lp = palette(l, dark)
                Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (here) lp.hue else base.card).clickable(role = Role.Tab) { chosen = l }.semantics { selected = here }.padding(horizontal = 18.dp), Alignment.Center) {
                    Text(l.title, style = Type.strong, color = if (here) lp.onHue else base.ink)
                }
            }
        }
        InLanguage(lang, dark) {
            val p = LocalPalette.current
            val all = courses.getValue(lang).chapters.filter { s.heritage || !it.home }
            val groups = listOf("Written for you" to all.filter { it.personal }) + Level.entries.map { l -> l.name to all.filter { !it.personal && it.level == l } }
            groups.forEach { (name, list) ->
                if (list.isEmpty()) return@forEach
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text(name, Modifier.weight(1f), style = Type.title, color = base.ink)
                    Text("${list.count { it.id in s.done }} of ${list.size}", style = Type.small, color = base.quiet)
                }
                list.forEach { c ->
                    val done = c.id in s.done
                    val now = s.placed && c.id == next?.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (now) p.hue else base.card)
                            .clickable(role = Role.Button) { onLesson(lang, c) }.padding(12.dp),
                        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(p.hue).padding(6.dp)) { Picture(c.picture, p, Modifier.fillMaxSize()) }
                        Column(Modifier.weight(1f)) {
                            Text(c.title, style = Type.strong, color = if (now) p.onHue else base.ink)
                            if (now) Text("Up next", style = Type.small, color = p.onHue)
                        }
                        if (done) Box(Modifier.semantics { contentDescription = "Finished" }) { Icon(Glyph.CHECK, base.right) }
                    }
                }
            }
        }
    }
}

@Composable
private fun You(app: Store, dark: Boolean, account: Account, onPlacement: (Lang) -> Unit) = Page {
    val base = LocalPalette.current
    if (account.available) AccountCard(app, account)
    Lang.entries.forEach { lang ->
        InLanguage(lang, dark) {
            val p = LocalPalette.current
            val s = app[lang]
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(base.card).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(lang.title, style = Type.title, color = base.ink)
                        val streak = s.streak(today())
                        if (s.on) Text(if (streak == 0) "No streak yet" else if (streak == 1) "1 day in a row" else "$streak days in a row", style = Type.small, color = base.quiet)
                    }
                    LangSwitch(app, lang)
                }
                if (s.on) {
                    TimeButton(app, lang, base.ink)
                    if (s.placed) {
                        Spacer(Modifier.height(8.dp))
                        Skill.entries.forEach { skill -> SkillBar(skill, s.ability[skill.ordinal], base, p) }
                        if (s.mem.isNotEmpty()) Text("${s.mem.size} phrases met, ${s.mem.count { it.value.strength >= 21 }} of them good for three weeks or more", Modifier.padding(top = 10.dp), style = Type.small, color = base.quiet)
                    }
                    if (s.note.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Editable("What your own chapters work on", s.note, Personal.NOTE_LENGTH) { app.edit { s.note = it } }
                    }
                    QuietButton(if (s.placed) "Check my level again" else "Check my level", Modifier.padding(top = 4.dp), color = base.ink) { onPlacement(lang) }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(base.card).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Show Russian stress", style = Type.strong, color = base.ink)
            Text("молоко${STRESS} or молоко", style = Type.line, color = base.quiet)
        }
        Switch(app.stressMarks, app::showStress, Modifier.semantics { contentDescription = "Show Russian stress" })
    }
}

@Composable
private fun AccountCard(app: Store, account: Account) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(20.dp)) {
        Text("Chapters written for you", style = Type.title, color = p.ink)
        Spacer(Modifier.height(6.dp))
        if (account.name == null) {
            Text(
                "Sign in and about every third lesson will be built around your own mistakes. Your progress is backed up too. " +
                    "Your mistakes, levels and interests are sent to Google's Gemini to write the chapters.",
                style = Type.body, color = p.ink,
            )
            Spacer(Modifier.height(14.dp))
            BigButton(if (account.busy) "Signing in…" else "Sign in with Google", back = p.ink, front = p.paper, enabled = !account.busy, onClick = account.signIn)
        } else {
            Text(if (account.busy) "Updating…" else "Signed in as ${account.name}", style = Type.small, color = p.quiet)
            Spacer(Modifier.height(14.dp))
            Editable("What do you like? Chapters will be set there", app.interests, 200) { app.edit { interests = it } }
            QuietButton("Sign out", color = p.ink, onClick = account.signOut)
        }
        account.problem?.let { Text(it, Modifier.padding(top = 8.dp), style = Type.small, color = p.ink) }
    }
}

/** Text that stays as it is until Save is tapped. */
@Composable
private fun Editable(label: String, saved: String, limit: Int, onSave: (String) -> Unit) {
    val p = LocalPalette.current
    var text by remember(saved) { mutableStateOf(saved) }
    Text(label, style = Type.small, color = p.quiet)
    Spacer(Modifier.height(6.dp))
    BasicTextField(
        text, { text = it.take(limit) }, Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = Type.body.copy(color = p.ink), cursorBrush = SolidColor(p.ink),
        decorationBox = { field -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.5.dp, p.line, RoundedCornerShape(16.dp)).padding(14.dp)) { field() } },
    )
    if (text != saved) QuietButton("Save", color = p.ink) { onSave(text.trim()) }
}

/** One segment per level, A1 to C1, filled to where this skill stands. */
@Composable
private fun SkillBar(skill: Skill, ability: Float, base: Palette, p: Palette) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) { contentDescription = "${skill.title}: ${levelOf(ability)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(skill.title, Modifier.weight(0.34f), style = Type.small, color = base.ink)
        Row(Modifier.weight(0.54f), Arrangement.spacedBy(4.dp)) {
            repeat(Level.entries.size) { i ->
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(base.line)) {
                    Box(Modifier.fillMaxWidth((ability - i).coerceIn(0f, 1f)).fillMaxHeight().background(p.hue))
                }
            }
        }
        Text(levelOf(ability).name, Modifier.weight(0.12f).padding(start = 10.dp), style = Type.small, color = base.ink)
    }
}

/** "New to this" goes straight to A1; everyone else gets twelve quick questions. */
@Composable
fun PlacementScreen(app: Store, course: Course, speech: Speech, onDone: () -> Unit, onLeave: () -> Unit) {
    val p = LocalPalette.current
    val lang = course.lang
    var heritage by remember { mutableStateOf(false) }
    val test = remember(heritage) { Placement(course, canListen = speech.hasVoice(lang) == true, heritage = heritage) }
    var card by remember { mutableStateOf<Card.Drill?>(null) }
    var step by remember { mutableIntStateOf(0) } // 0 asking, 1 testing, 2 result
    var found by remember { mutableStateOf(FloatArray(4)) }
    val stage = remember(heritage) { Stage(lang, speech, app.stressMarks, false, strict = heritage) { true } }
    BackHandler(onBack = onLeave)
    fun save(ability: FloatArray) {
        app.edit { app[lang].also { s -> ability.copyInto(s.ability); s.placed = true; s.heritage = heritage; s.half = null } }
        onDone()
    }
    Column(Modifier.fillMaxSize().background(if (step == 1) p.paper else p.hue).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyph.CLOSE, "Leave", Color.Transparent, if (step == 1) p.ink else p.onHue, onClick = onLeave)
            if (step == 1) Box(Modifier.weight(1f).padding(horizontal = 12.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.line)) {
                Box(Modifier.fillMaxWidth((test.count / test.total.toFloat()).coerceAtLeast(0.02f)).fillMaxHeight().background(p.hue))
            }
        }
        Box(Modifier.weight(1f).widthIn(max = 560.dp)) {
            if (step == 1) {
                val c = card ?: return@Box
                androidx.compose.runtime.key(test.count) {
                    DrillCard(c, stage, placement = true) { right ->
                        speech.stop()
                        test.answer(c, right)
                        val following = test.next()
                        if (following == null) { found = test.result(); step = 2 } else card = following
                    }
                }
            } else Column(Modifier.fillMaxSize().padding(24.dp)) {
                Picture(if (step == 0) "signpost" else if (step == 3) "letter" else "skyline", p, Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(20.dp))
                if (step == 3) {
                    Text("Then we'll test your pen, not your ear", style = Type.title, color = p.onHue)
                    Spacer(Modifier.height(10.dp))
                    Text("Your lessons will follow your grammar and spelling, and start with what growing up with ${lang.title} doesn't teach. Spelling counts here.", style = Type.body, color = p.onHue)
                    Spacer(Modifier.height(24.dp))
                    BigButton("Test me", back = p.pop, front = DeepInk) { card = test.next(); step = 1 }
                } else if (step == 0) {
                    Text("How much ${lang.title} do you have?", style = Type.title, color = p.onHue)
                    Spacer(Modifier.height(10.dp))
                    Text("Twelve quick questions find your level. They get harder when you're right, so expect to miss some.", style = Type.body, color = p.onHue)
                    Spacer(Modifier.height(24.dp))
                    BigButton("I know some. Test me", back = p.pop, front = DeepInk) { card = test.next(); step = 1 }
                    Spacer(Modifier.height(10.dp))
                    if (course.hasHome) {
                        BigButton("I grew up speaking it", back = Color.White, front = DeepInk) { heritage = true; step = 3 }
                        Spacer(Modifier.height(10.dp))
                    }
                    BigButton("I'm starting from zero", back = Color.White.copy(alpha = 0.16f)) { save(FloatArray(4)) }
                } else {
                    val level = levelOf(if (heritage) found[Skill.WRITE.ordinal] else found.average().toFloat())
                    Text(if (heritage) "Grammar: ${level.name}" else "Start at ${level.name}", style = Type.giant, color = p.onHue)
                    Spacer(Modifier.height(10.dp))
                    Text("Lessons keep adjusting as you answer, one skill at a time.", style = Type.body, color = p.onHue)
                    Spacer(Modifier.height(24.dp))
                    BigButton("Start the first lesson", back = p.pop, front = DeepInk) { save(found) }
                    if (level > Level.A1) QuietButton("That's too hard. Start one level lower", Modifier.fillMaxWidth(), color = p.onHue) { save(FloatArray(4) { (found[it] - 1).coerceAtLeast(0f) }) }
                }
            }
        }
    }
}
