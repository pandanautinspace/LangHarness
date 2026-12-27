package com.example.data.model

import androidx.annotation.Keep
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class StudyLanguage(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val localeTag: String,
    val defaultGreeting: String,
    val wordLabel: String
) {
    RUSSIAN(
        code = "ru",
        displayName = "Russian",
        nativeName = "Русский",
        localeTag = "ru-RU",
        defaultGreeting = "Добрый день",
        wordLabel = "Слово"
    ),
    FRENCH(
        code = "fr",
        displayName = "French",
        nativeName = "Français",
        localeTag = "fr-FR",
        defaultGreeting = "Bonjour",
        wordLabel = "Mot"
    );

    companion object {
        fun fromCode(code: String?): StudyLanguage =
            entries.firstOrNull { it.code == code } ?: RUSSIAN
    }
}

enum class SkillType(
    val key: String,
    val label: String,
    val shortLabel: String
) {
    READING("reading", "Reading", "R"),
    LISTENING("listening", "Listening", "L"),
    WRITING("writing", "Writing", "W"),
    SPEAKING("speaking", "Speaking", "S"),
    GRAMMAR("grammar", "Grammar", "G"),
    VOCABULARY("vocabulary", "Vocabulary", "V");

    companion object {
        fun fromKey(key: String?): SkillType =
            entries.firstOrNull { it.key == key?.lowercase(Locale.ROOT) } ?: VOCABULARY
    }
}

enum class CefrLevel(val code: String, val title: String, val baseScore: Int) {
    A1("A1", "Beginner", 0),
    A2("A2", "Elementary", 100),
    B1("B1", "Intermediate", 200),
    B2("B2", "Upper-Int.", 300),
    C1("C1", "Advanced", 400),
    C2("C2", "Mastery", 500);

    companion object {
        fun fromScore(score: Int): CefrLevel = when {
            score >= 500 -> C2
            score >= 400 -> C1
            score >= 300 -> B2
            score >= 200 -> B1
            score >= 100 -> A2
            else -> A1
        }

        fun progressInBand(score: Int): Float {
            val clamped = score.coerceIn(0, 600)
            if (clamped >= 600) return 1f
            return (clamped % 100) / 100f
        }
    }
}

enum class ReviewRating(
    val key: String,
    val label: String,
    val quality: Int
) {
    AGAIN("again", "Again", 1),
    HARD("hard", "Hard", 3),
    GOOD("good", "Good", 4),
    EASY("easy", "Easy", 5);

    companion object {
        fun fromKey(key: String?): ReviewRating =
            entries.firstOrNull { it.key == key } ?: GOOD
    }
}

@Keep
data class Sm2Result(
    val easeFactor: Double,
    val intervalDays: Int,
    val repetitions: Int,
    val lapses: Int,
    val dueAtMillis: Long,
    val lastRating: String
)

object Sm2Scheduler {
    private const val DAY_MS = 86_400_000L

    fun schedule(
        currentEase: Double,
        currentIntervalDays: Int,
        currentRepetitions: Int,
        currentLapses: Int,
        rating: ReviewRating,
        nowMillis: Long = System.currentTimeMillis()
    ): Sm2Result {
        val q = rating.quality
        val newEase = max(
            1.3,
            (currentEase + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))).coerceAtMost(4.0)
        )

        val roundedEase = (newEase * 100.0).roundToInt() / 100.0

        val (newReps, newInterval, newLapses, dueDelayMs) = when (rating) {
            ReviewRating.AGAIN -> Quad(0, 0, (currentLapses + 1).coerceAtMost(1000), 10 * 60_000L)
            ReviewRating.HARD -> {
                val interval = when {
                    currentRepetitions == 0 -> 1
                    else -> max(1, (currentIntervalDays * 1.2).roundToInt())
                }.coerceAtMost(3650)
                Quad((currentRepetitions + 1).coerceAtMost(1000), interval, currentLapses, interval * DAY_MS)
            }
            ReviewRating.GOOD -> {
                val interval = when (currentRepetitions) {
                    0 -> 1
                    1 -> 6
                    else -> max(2, (currentIntervalDays * roundedEase).roundToInt())
                }.coerceAtMost(3650)
                Quad((currentRepetitions + 1).coerceAtMost(1000), interval, currentLapses, interval * DAY_MS)
            }
            ReviewRating.EASY -> {
                val interval = when (currentRepetitions) {
                    0 -> 4
                    1 -> 10
                    else -> max(4, (currentIntervalDays * roundedEase * 1.3).roundToInt())
                }.coerceAtMost(3650)
                Quad((currentRepetitions + 1).coerceAtMost(1000), interval, currentLapses, interval * DAY_MS)
            }
        }

        return Sm2Result(
            easeFactor = roundedEase,
            intervalDays = newInterval,
            repetitions = newReps,
            lapses = newLapses,
            dueAtMillis = nowMillis + dueDelayMs,
            lastRating = rating.key
        )
    }

    fun formatIntervalPreview(
        currentEase: Double,
        currentIntervalDays: Int,
        currentRepetitions: Int,
        currentLapses: Int,
        rating: ReviewRating
    ): String {
        val preview = schedule(currentEase, currentIntervalDays, currentRepetitions, currentLapses, rating)
        return when {
            rating == ReviewRating.AGAIN -> "10m"
            preview.intervalDays <= 1 -> "1d"
            preview.intervalDays < 30 -> "${preview.intervalDays}d"
            preview.intervalDays < 365 -> "${preview.intervalDays / 30}mo"
            else -> "${preview.intervalDays / 365}y"
        }
    }

    private data class Quad(val a: Int, val b: Int, val c: Int, val d: Long)
}

object SkillLevelMaps {
    fun defaultMap(baseScore: Int = 30): Map<String, Int> =
        SkillType.entries.associate { it.key to baseScore.coerceIn(0, 600) }

    fun normalize(raw: Map<String, Long>?): Map<String, Int> =
        SkillType.entries.associate { skill ->
            skill.key to ((raw?.get(skill.key) ?: 30L).toInt().coerceIn(0, 600))
        }

    fun toLongMap(levels: Map<String, Int>): Map<String, Long> =
        SkillType.entries.associate { skill ->
            skill.key to (levels[skill.key] ?: 30).coerceIn(0, 600).toLong()
        }

    fun cefrSummary(levels: Map<String, Int>): String {
        val r = CefrLevel.fromScore(levels[SkillType.READING.key] ?: 30).code
        val l = CefrLevel.fromScore(levels[SkillType.LISTENING.key] ?: 30).code
        val w = CefrLevel.fromScore(levels[SkillType.WRITING.key] ?: 30).code
        val s = CefrLevel.fromScore(levels[SkillType.SPEAKING.key] ?: 30).code
        return "R: $r • L: $l • W: $w • S: $s"
    }

    fun weakestSkills(levels: Map<String, Int>, count: Int = 2): List<SkillType> =
        SkillType.entries
            .sortedBy { levels[it.key] ?: 30 }
            .take(count)

    fun averageLevel(levels: Map<String, Int>): CefrLevel {
        if (levels.isEmpty()) return CefrLevel.A1
        val avg = SkillType.entries.map { levels[it.key] ?: 30 }.average().roundToInt()
        return CefrLevel.fromScore(avg)
    }
}
