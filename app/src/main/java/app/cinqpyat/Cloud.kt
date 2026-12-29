package app.cinqpyat

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/** What the screens need to know about signing in. */
class Account(
    val available: Boolean = false, val name: String? = null, val busy: Boolean = false, val problem: String? = null,
    val signIn: () -> Unit = {}, val signOut: () -> Unit = {},
)

/**
 * Everything that leaves the phone: backing up progress, having lessons written ahead, and marking what the
 * learner writes. Without an account, a connection or a Firebase setup, the built-in course carries on alone.
 */
class Cloud(private val app: App) : Tutor {
    // The main thread, because that's where progress is read and changed.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()
    private val configured = runCatching { FirebaseApp.initializeApp(app) != null }.getOrDefault(false) && webClientId(app) != null
    private var name by mutableStateOf<String?>(null)
    private var busy by mutableStateOf(false)
    private var problem by mutableStateOf<String?>(null)

    init {
        if (configured) Firebase.auth.addAuthStateListener { a -> name = a.currentUser?.let { it.email ?: it.displayName ?: "your account" } }
    }

    fun account(context: Context) = Account(configured, name, busy, problem, { signIn(context) }, { signOut(context) })

    private fun signIn(context: Context) {
        problem = null
        busy = true
        onGoogleSignInClicked(
            context, CredentialManager.create(context), scope = scope,
            onAuthSuccess = { busy = false; refresh() },
            onAuthError = { busy = false; problem = it },
            onAuthCancelled = { busy = false },
        )
    }

    private fun signOut(context: Context) = performSignOut(CredentialManager.create(context), scope) { problem = null }

    /** Back up and restore, then write lessons until each language has a few waiting. */
    fun refresh(write: Boolean = true) {
        if (!configured || Firebase.auth.currentUser == null) return
        scope.launch {
            lock.withLock {
                busy = true
                try {
                    if (!sync()) return@withLock
                    problem = null
                    if (write && stock()) sync()
                } catch (e: TimeoutCancellationException) {
                    failed(e)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed(e)
                } finally {
                    busy = false
                }
            }
        }
    }

    private fun failed(e: Exception) {
        Log.w("Cloud", "sync or writing failed", e)
        problem = if (e is QuotaExceededException) "Gemini's free limit is used up for now. Lessons already written still work, and more will come later."
        else "Couldn't reach your account or Gemini. It will try again after your next lesson."
    }

    // ---------------------------------------------------------------- Progress

    private suspend fun sync(): Boolean = withTimeout(40_000) {
        val user = Firebase.auth.currentUser ?: return@withTimeout false
        val store = app.store
        if (store.owner.isNotEmpty() && store.owner != user.uid) {
            problem = "This phone's progress belongs to a different account. Sign in with that one to back it up."
            return@withTimeout false
        }
        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
        val me = db.collection("users").document(user.uid)
        suspend fun CollectionReference.ours() =
            get(Source.SERVER).await().documents.filter { it.id.startsWith(Records.PREFIX) }.associate { it.id to it.data.orEmpty() }
        val profile = me.get(Source.SERVER).await().data
        val cards = me.collection("reviewCards").ours()
        val lessons = me.collection("lessons").ours()
        val days = me.collection("reviewSessions").ours()

        store.edit {
            Records.restore(this, profile, cards.values, lessons.values, days.values)
            owner = user.uid
        }
        if (!store.welcomed && Lang.entries.any { store[it].on && store[it].placed }) store.welcome()
        // Someone who has only just signed in, with no history here or there, has nothing to save yet.
        if (Lang.entries.none { store[it].placed }) return@withTimeout true

        val now = FieldValue.serverTimestamp()
        val stamp = mapOf("userId" to user.uid, "createdAt" to now, "updatedAt" to now)
        val today = today()
        val writes = mutableListOf<(WriteBatch) -> Unit>()
        val mine = Records.profile(store, profile, today)
        writes += { b -> if (profile == null) b.set(me, mine + stamp) else b.update(me, mine + ("updatedAt" to now)) }
        fun plan(where: CollectionReference, have: Map<String, Doc>, want: Map<String, Doc>, changeable: Set<String>) {
            val (new, changed) = Records.changes(have, want, changeable)
            new.forEach { (id, d) -> writes += { it.set(where.document(id), d + stamp) } }
            changed.forEach { (id, d) -> writes += { it.update(where.document(id), d + ("updatedAt" to now)) } }
        }
        for (lang in Lang.entries) {
            val s = store[lang]
            val course = app.course(lang)
            plan(me.collection("reviewCards"), cards, Records.cards(lang, s, course), Records.CARD_CHANGES)
            plan(me.collection("lessons"), lessons, Records.lessons(lang, s, course, today, store::content), Records.LESSON_CHANGES)
            plan(me.collection("reviewSessions"), days, Records.days(lang, s), emptySet())
        }
        writes.chunked(400).forEach { some -> db.batch().also { b -> some.forEach { it(b) } }.commit().await() }
        true
    }

    // ---------------------------------------------------------------- Writing lessons ahead

    /** Languages take turns, so both have something waiting even if the day's limit runs out. */
    private suspend fun stock(): Boolean {
        var made = false
        val stuck = mutableSetOf<Lang>()
        while (true) {
            val lang = Lang.entries.filter { app.store[it].run { on && placed && waiting.size < Path.AHEAD } && it !in stuck }
                .minByOrNull { app.store[it].waiting.size } ?: return made
            if (if (Path.wantsReal(app.store[lang])) pickReal(lang) else compose(lang)) made = true else stuck += lang
        }
    }

    private fun newId(lang: Lang) = "${lang.code}-${today()}-${app.store[lang].written.size}"

    /** Writes and checks one lesson. A second bad attempt is dropped; the next refresh tries again. */
    private suspend fun compose(lang: Lang): Boolean {
        val s = app.store[lang]
        val brief = Path.brief(s, app.course(lang), today(), app.speech.hasVoice(lang) != false)
        val words = if (lang == Lang.RU) withContext(Dispatchers.IO) { app.words } else null
        var last: Rejected? = null
        repeat(2) {
            val reply = ask(Writer.prompt(brief, s, app.store.interests, app.store.wishes, last))
            try {
                val lesson = withContext(Dispatchers.Default) { Writer.check(reply, lang, words, last) }
                app.store.shelve(lang, brief, lesson, newId(lang))
                return true
            } catch (e: Rejected) {
                Log.w("Cloud", "lesson rejected: ${e.message}")
                last = e
            }
        }
        return false
    }

    private suspend fun pickReal(lang: Lang): Boolean {
        val s = app.store[lang]
        val seen = s.written.values.map { it.link }
        val article = articles(lang)?.filter { it.link !in seen }?.let { Real.suited(it, levelOf(s.ability[Skill.READ.ordinal])) } ?: return compose(lang)
        return study(article) != null
    }

    private suspend fun study(whole: Article): String? {
        val s = app.store[whole.lang]
        val level = levelOf(s.ability[Skill.READ.ordinal])
        val article = whole.opening(Real.length(level))
        var problems = emptyList<String>()
        repeat(2) {
            try {
                val content = Real.check(ask(Real.prompt(article, level, problems)), article)
                val id = newId(whole.lang)
                app.store.put(id, content)
                app.store.edit { s.written[id] = Entry(id, article.title, content.getJSONObject("help").optString("before"), level, Path.REAL, null, listOf(Skill.READ), link = article.link) }
                return id
            } catch (e: Rejected) {
                Log.w("Cloud", "reading rejected: ${e.message}")
                problems = e.problems
            }
        }
        return null
    }

    // ---------------------------------------------------------------- During a lesson

    override val ready get() = configured && name != null

    /** Null instead of an error: a lesson carries on without help. */
    private suspend fun <T> quietly(work: suspend () -> T): T? = try { work() } catch (e: TimeoutCancellationException) { failed(e); null }
        catch (e: CancellationException) { throw e } catch (e: Exception) { failed(e); null }

    override suspend fun hints(lang: Lang, level: Level, f: Finish, answer: String) = if (!ready) null else quietly {
        JSONObject(ask(Coach.hints(lang, level, f, answer))).optJSONArray("hints").objects()
            .map { Hint(it.optString("where"), it.optString("hint")) }.filter { it.hint.isNotBlank() }
    }

    override suspend fun mark(lang: Lang, level: Level, f: Finish, answer: String, take: Take?) = if (!ready) null else quietly {
        val prompt = (if (take == null) Coach.mark(lang, level, f, answer) else Coach.listen(lang, level, f)) + Coach.wishes(app.store.wishes)
        Coach.read(ask(prompt, take))
    }

    override suspend fun explain(article: Article, words: List<String>) = if (!ready) null else quietly {
        JSONObject(ask(Coach.explain(article, words))).optJSONArray("words").objects().map { Gloss(it.optString("text"), it.optString("en")) }.filter { it.english.isNotBlank() }
    }

    private val shelf = mutableMapOf<Lang, Pair<Long, List<Article>>>()
    override suspend fun articles(lang: Lang): List<Article>? {
        shelf[lang]?.let { (day, list) -> if (day == today()) return list }
        val level = levelOf(app.store[lang].ability[Skill.READ.ordinal])
        return try { withContext(Dispatchers.IO) { Real.fetch(lang, level) }.also { shelf[lang] = today() to it } }
        catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("Cloud", "no articles", e); null }
    }

    override suspend fun prepare(article: Article): String? = if (!ready) null else quietly { study(article) }

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                maxOutputTokens = 16384
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    /**
     * Slovo & Mot falls back to gemini-3.5-flash-lite. Not here: asked for lessons, it made up Russian words and
     * grammar rules. If this model is busy, waiting is better.
     */
    private suspend fun ask(prompt: String, take: Take? = null): String = withTimeout(120_000) {
        model.generateContent(content { take?.let { inlineData(it.wav, "audio/wav") }; text(prompt) }).text
    } ?: error("empty reply")
}
