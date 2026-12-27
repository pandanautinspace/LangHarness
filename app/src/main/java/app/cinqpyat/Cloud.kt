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
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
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
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/** What the screens need to know about signing in. */
class Account(
    val available: Boolean = false, val name: String? = null, val busy: Boolean = false, val problem: String? = null,
    val signIn: () -> Unit = {}, val signOut: () -> Unit = {},
)

/**
 * Everything that leaves the phone: backing up progress and having chapters written. It all happens after a
 * lesson and never during one. Without an account, a connection or a Firebase setup, the app carries on alone.
 */
class Cloud(private val app: App) {
    // The main thread, because that's where progress is read and changed.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()
    private val ready = runCatching { FirebaseApp.initializeApp(app) != null }.getOrDefault(false) && webClientId(app) != null
    private var name by mutableStateOf<String?>(null)
    private var busy by mutableStateOf(false)
    private var problem by mutableStateOf<String?>(null)

    init {
        if (ready) Firebase.auth.addAuthStateListener { a -> name = a.currentUser?.let { it.email ?: it.displayName ?: "your account" } }
    }

    fun account(context: Context) = Account(ready, name, busy, problem, { signIn(context) }, { signOut(context) })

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

    /** Back up and restore, then write a chapter for whichever languages want one. */
    fun refresh(write: Boolean = true) {
        if (!ready || Firebase.auth.currentUser == null) return
        scope.launch {
            lock.withLock {
                busy = true
                try {
                    if (!sync()) return@withLock
                    if (write && Lang.entries.map { compose(it) }.any { it }) sync()
                    problem = null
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
        problem = "Couldn't reach your account. It will try again after your next lesson."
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
            owner = user.uid
            Records.restore(this, profile, cards.values, lessons.values, days.values)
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
            plan(me.collection("lessons"), lessons, Records.lessons(lang, s, course, today), Records.LESSON_CHANGES)
            plan(me.collection("reviewSessions"), days, Records.days(lang, s), emptySet())
        }
        writes.chunked(400).forEach { some -> db.batch().also { b -> some.forEach { it(b) } }.commit().await() }
        true
    }

    // ---------------------------------------------------------------- Chapters

    /** Has the next personal chapter written and checked. A second bad attempt is dropped; the built-in course fills in. */
    private suspend fun compose(lang: Lang): Boolean {
        val s = app.store[lang]
        val course = app.course(lang)
        if (!Personal.wanted(s, course)) return false
        var problems = emptyList<String>()
        repeat(2) {
            val before = s.note
            val reply = JSONObject(ask(Personal.prompt(s, course, app.store.interests, problems)))
            try {
                val id = Personal.id(s, today())
                val chapter = Personal.read(reply.getString("chapter"), id, minOf(s.level, course.top), course)
                app.store.edit {
                    s.personal[id] = chapter.source
                    // If the learner changed the note while this was being written, theirs stays.
                    if (s.note == before) s.note = reply.optString("note").trim().take(Personal.NOTE_LENGTH)
                }
                return true
            } catch (e: Rejected) {
                Log.w("Cloud", "chapter rejected: ${e.message}")
                problems = e.problems
            }
        }
        return false
    }

    private val shape = Schema.obj(
        mapOf(
            "note" to Schema.string("What you have noticed about the learner, addressed to them"),
            "chapter" to Schema.string("The chapter, in the line format described, with a newline after every line"),
        ),
    )

    private fun model(name: String, thinking: ThinkingLevel) = Firebase.ai.generativeModel(
        modelName = name,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = shape
            maxOutputTokens = 8192
            thinkingConfig = thinkingConfig { thinkingLevel = thinking }
        },
    )

    /** The same two models as Slovo & Mot, with longer limits because nobody is waiting. */
    private suspend fun ask(prompt: String): String {
        try {
            withTimeout(60_000) { model("gemini-4-hydrogen", ThinkingLevel.LOW).generateContent(prompt).text }?.let { return it }
        } catch (e: TimeoutCancellationException) {
            Log.w("Cloud", "first model timed out", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Cloud", "first model failed", e)
        }
        return withTimeout(60_000) { model("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL).generateContent(prompt).text }
            ?: error("empty reply")
    }
}
