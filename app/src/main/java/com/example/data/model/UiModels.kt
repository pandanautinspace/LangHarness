package com.example.data.model

import androidx.annotation.Keep

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AsyncActionState<out T> {
    data object Idle : AsyncActionState<Nothing>
    data object Loading : AsyncActionState<Nothing>
    data class Success<T>(val data: T) : AsyncActionState<T>
    data class Error(val message: String) : AsyncActionState<Nothing>
}

@Keep
data class GeneratedLessonDraft(
    val language: StudyLanguage,
    val dateKey: String,
    val topicTitle: String,
    val topicSummary: String,
    val targetCefrSummary: String,
    val focusSkills: List<String>,
    val estimatedMinutes: Int,
    val readingPassage: ReadingPassage,
    val listeningExercise: ListeningExercise,
    val grammarFocus: GrammarFocus,
    val writingPrompt: WritingPrompt,
    val speakingPrompt: SpeakingPrompt,
    val challengingItems: List<ChallengingItem>
)

@Keep
data class WritingEvaluation(
    val score: Int,
    val correctedText: String,
    val feedback: String,
    val naturalTip: String,
    val newCards: List<ChallengingItem> = emptyList()
)

@Keep
data class SpeakingEvaluation(
    val score: Int,
    val feedback: String,
    val pronunciationTip: String,
    val encouragement: String,
    val heardTranscript: String = "",
    val pronunciationScore: Int = score,
    val accuracyScore: Int = score,
    val fluencyScore: Int = score,
    val wordIssues: List<String> = emptyList(),
    val gradedFromAudio: Boolean = false
)

@Keep
data class ReviewQuizQuestion(
    val cardId: String,
    val skillType: String,
    val questionMode: String, // "choice", "listening", "grammar_fill"
    val prompt: String,
    val audioText: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val targetTerm: String,
    val transliteration: String,
    val meaning: String
)

@Keep
data class ReviewQuiz(
    val language: StudyLanguage,
    val title: String,
    val questions: List<ReviewQuizQuestion>
)

@Keep
data class AiStrategyEvolution(
    val strategySummary: String,
    val promptDirectives: String,
    val encouragement: String,
    val recommendedFocusSkill: String,
    val recommendedReminderHour: Int,
    val notificationTitle: String,
    val notificationBody: String,
    val suggestedContentTopic: String
)

@Keep
data class SentenceBreakdown(
    val original: String,
    val transliteration: String,
    val translation: String,
    val note: String
)

@Keep
data class RealContentBreakdown(
    val language: StudyLanguage,
    val title: String,
    val sourceStyle: String,
    val estimatedCefr: String,
    val culturalContext: String,
    val sentences: List<SentenceBreakdown>,
    val keyItems: List<ChallengingItem>
)

@Keep
data class ProgressionRank(
    val levelNumber: Int,
    val title: String,
    val currentLevelXp: Int,
    val nextLevelXp: Int
) {
    val progress: Float get() = if (nextLevelXp <= 0) 1f else (currentLevelXp.toFloat() / nextLevelXp).coerceIn(0f, 1f)

    companion object {
        private val TITLES = listOf(
            "Curious Traveler",
            "Café Conversationalist",
            "Street Reader",
            "Dual-Tongue Explorer",
            "Literary Flâneur",
            "Salon Storyteller",
            "Bilingual Diplomat",
            "Polyglot Virtuoso"
        )

        fun fromXp(totalXp: Long): ProgressionRank {
            val safe = totalXp.coerceAtLeast(0L).toInt()
            val perLevel = 250
            val lvl = (safe / perLevel) + 1
            val inBand = safe % perLevel
            val title = TITLES.getOrElse((lvl - 1).coerceAtMost(TITLES.lastIndex)) { "Polyglot Virtuoso" }
            return ProgressionRank(lvl, title, inBand, perLevel)
        }
    }
}

@Keep
data class MilestoneBadge(
    val id: String,
    val title: String,
    val subtitle: String,
    val unlocked: Boolean
)

