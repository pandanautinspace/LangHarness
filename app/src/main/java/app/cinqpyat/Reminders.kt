package app.cinqpyat

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.ZonedDateTime

private const val CHANNEL = "lessons"
private const val REMIND = "app.cinqpyat.REMIND"
private const val SNOOZE = "app.cinqpyat.SNOOZE"
const val EXTRA_LANG = "lang"
const val EXTRA_NUDGE = "nudge"

fun nextReminder(now: ZonedDateTime, hour: Int, minute: Int): ZonedDateTime {
    val today = now.toLocalDate().atTime(hour, minute).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(hour, minute).atZone(now.zone)
}

/** What a reminder leans on. All of them are true; they differ in what they put first. */
enum class Nudge { STREAK, PROGRESS, STORY }

/** Mostly the kind that has worked best so far, but the others still get a turn. */
fun Store.nudge(able: List<Nudge>, rng: kotlin.random.Random = kotlin.random.Random.Default): Nudge {
    fun rate(n: Nudge) = nudges[n].let { ((it?.get(1) ?: 0) + 1f) / ((it?.get(0) ?: 0) + 2f) }
    return if (rng.nextInt(4) == 0) able.random(rng) else able.shuffled(rng).maxBy(::rate)
}

object Reminders {
    fun scheduleAll(app: App) = Lang.entries.forEach { schedule(app, it) }

    /** Inexact on purpose: a lesson can start a few minutes late, and exact alarms need a special permission. */
    fun schedule(app: App, lang: Lang) {
        val alarms = app.getSystemService(AlarmManager::class.java)
        val pending = broadcast(app, REMIND, lang)
        val s = app.store[lang]
        if (!s.on) { alarms.cancel(pending); return }
        val at = nextReminder(ZonedDateTime.now(), s.hour, s.minute).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun snooze(app: App, lang: Lang) {
        app.getSystemService(NotificationManager::class.java).cancel(lang.ordinal)
        app.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 3_600_000, broadcast(app, REMIND, lang, again = true))
    }

    private fun broadcast(app: App, action: String, lang: Lang, again: Boolean = false): PendingIntent =
        PendingIntent.getBroadcast(
            app, lang.ordinal + if (again) 10 else 0,
            Intent(app, ReminderReceiver::class.java).setAction(action).putExtra(EXTRA_LANG, lang.code),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun cancel(app: App, lang: Lang) = app.getSystemService(NotificationManager::class.java).cancel(lang.ordinal)

    fun notify(app: App, lang: Lang) {
        val s = app.store[lang]
        if (!s.on || today() in s.days || !canNotify(app)) return
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily lessons", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val kind = app.store.nudge(Nudge.entries.filter { nudge(it, lang, s, today()) != null }.ifEmpty { listOf(Nudge.STORY) })
        val (title, text) = nudge(kind, lang, s, today()) ?: message(app.course(lang), s, today())
        app.store.edit { nudges.getOrPut(kind) { IntArray(2) }[0]++ }
        val open = PendingIntent.getActivity(
            app, lang.ordinal,
            Intent(app, MainActivity::class.java).putExtra(EXTRA_LANG, lang.code).putExtra(EXTRA_NUDGE, kind.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            lang.ordinal,
            Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(if (lang == Lang.FR) 0xFF2B3FBF.toInt() else 0xFFC8321F.toInt())
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(Notification.Action.Builder(null, "In an hour", broadcast(app, SNOOZE, lang)).build())
                .build(),
        )
    }

    /** Null when there's nothing true to say of this kind. */
    fun nudge(kind: Nudge, lang: Lang, s: LangState, today: Long): Pair<String, String>? = when (kind) {
        Nudge.STREAK -> s.streak(today).takeIf { it >= 2 }?.let { "$it days of ${lang.title} in a row" to "A lesson today makes it ${it + 1}." }
        Nudge.PROGRESS -> s.hard.values.count { it.strength >= Hard.LASTING }.takeIf { it > 0 }
            ?.let { "$it ${if (it == 1) "thing" else "things"} you found hard in ${lang.title} now stick" to "${s.hardest(today).size} more are ready to practise." }
        Nudge.STORY -> s.waiting.firstOrNull()?.let { "${lang.title}: ${it.title.spoken()}" to it.english }
    }

    /** The reminder is itself a tiny review: the phrase most in need of one, or today's hook. */
    fun message(course: Course, s: LangState, today: Long): Pair<String, String> {
        val fading = s.mem.entries.filter { it.value.due <= today }.maxByOrNull { it.value.urgency(today) }
            ?.let { course.find(it.key)?.second }
        val next = Planner(course).nextChapter(s)
        return when {
            fading != null -> "Remember “${fading.text.spoken()}”?" to "Five minutes of ${course.lang.title} will bring it back."
            next != null -> "${course.lang.title}: ${next.title}" to next.hook
            else -> "${course.lang.title}: five minutes" to "Today's review is ready."
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App
        val lang = Lang.of(intent.getStringExtra(EXTRA_LANG))
        when (intent.action) {
            REMIND -> lang?.let { Reminders.notify(app, it); Reminders.schedule(app, it) }
            SNOOZE -> lang?.let { Reminders.snooze(app, it) }
            // Alarms don't survive a restart, an update or a clock change.
            else -> Reminders.scheduleAll(app)
        }
    }
}
