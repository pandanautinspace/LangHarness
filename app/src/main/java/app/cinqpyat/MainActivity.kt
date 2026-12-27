package app.cinqpyat

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

sealed interface Screen {
    data object Main : Screen
    /** [then] is the chapter to open once the level is known, if one was picked. */
    data class Place(val lang: Lang, val then: Chapter?) : Screen
    data class Learn(val session: Session) : Screen
    data class Done(val session: Session) : Screen
}

/** Outlives rotation, so turning the phone doesn't restart a lesson. */
class Navigator : ViewModel() {
    var screen by mutableStateOf<Screen>(Screen.Main)
    var tab by mutableStateOf(Tab.TODAY)
}

class MainActivity : ComponentActivity() {
    private val app get() = application as App
    private lateinit var nav: Navigator
    private var canNotify by mutableStateOf(true)
    private var asked = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent) // before anything else touches Firebase
        if (savedInstanceState == null) app.cloud.refresh(write = false)
        enableEdgeToEdge()
        nav = ViewModelProvider(this)[Navigator::class.java]
        if (savedInstanceState == null) open(intent)
        setContent { AppTheme { Root() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    override fun onResume() {
        super.onResume()
        canNotify = Reminders.canNotify(this)
        app.speech.refresh()
    }

    override fun onStop() {
        super.onStop()
        app.speech.stop()
    }

    /** A tapped reminder goes straight into the lesson, unless one is already under way. */
    private fun open(intent: Intent?) {
        val lang = Lang.of(intent?.getStringExtra(EXTRA_LANG)) ?: return
        if (app.store.welcomed && nav.screen !is Screen.Learn) learn(lang, null)
    }

    private fun learn(lang: Lang, chapter: Chapter?) {
        val s = app.store[lang]
        Reminders.cancel(app, lang)
        nav.screen = if (!s.placed) Screen.Place(lang, chapter) else {
            val course = app.course(lang)
            // A voice engine that is still starting up counts as present.
            val plan = Planner(course).plan(s, today(), chapter, canListen = app.speech.hasVoice(lang) != false)
            Screen.Learn(Session(plan, course, s.pace))
        }
    }

    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && (!asked || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            asked = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    @Composable
    private fun Root() {
        val store = app.store
        val dark = isSystemInDarkTheme()
        val version = store.version
        // Any change to languages or times lands here.
        LaunchedEffect(Lang.entries.map { store[it].run { Triple(on, hour, minute) } }, store.welcomed) {
            if (store.welcomed) Reminders.scheduleAll(app)
        }
        val screen = nav.screen
        // Posters are dark in both themes, so the status bar needs light icons on them.
        val onPoster = screen is Screen.Done
        LaunchedEffect(onPoster, dark, version) {
            val clear = android.graphics.Color.TRANSPARENT
            val style = if (onPoster || dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
            enableEdgeToEdge(style, style)
        }
        when {
            !store.welcomed -> Welcome(store, app.cloud.account(this)) {
                store.welcome()
                if (!Reminders.canNotify(this)) allowNotifications()
            }
            screen is Screen.Place -> InLanguage(screen.lang, dark) {
                PlacementScreen(store, app.course(screen.lang), app.speech, onDone = { learn(screen.lang, screen.then) }, onLeave = { nav.screen = Screen.Main })
            }
            screen is Screen.Learn -> InLanguage(screen.session.lesson.lang, dark) {
                LessonScreen(
                    store, app.course(screen.session.lesson.lang), app.speech, screen.session,
                    onDone = { nav.screen = Screen.Done(screen.session); app.cloud.refresh() }, onLeave = { nav.screen = Screen.Main },
                    onKnown = { chapter ->
                        val lang = screen.session.lesson.lang
                        store.edit { store[lang].also { s -> s.done += chapter.id; if (s.half == chapter.id) s.half = null } }
                        learn(lang, null)
                    },
                )
            }
            screen is Screen.Done -> InLanguage(screen.session.lesson.lang, dark) { DoneScreen(store, screen.session) { nav.screen = Screen.Main } }
            else -> MainScreen(
                store, app.courses, app.speech, canNotify, nav.tab, { nav.tab = it },
                onLesson = ::learn, onPlacement = { nav.screen = Screen.Place(it, null) }, onAllowNotify = ::allowNotifications,
                account = app.cloud.account(this),
            )
        }
    }
}
