package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val activeLanguage: String = "ru",
    val dailyGoalMinutes: Long = 15L,
    val showTransliteration: Boolean = true,
    val showStressMarks: Boolean = true,
    val interests: List<String> = listOf("Travel", "Café & Food", "Culture"),
    val streakCount: Long = 0L,
    val longestStreak: Long = 0L,
    val totalLessonsCompleted: Long = 0L,
    val totalReviewsCompleted: Long = 0L,
    val lastCompletedDateKey: String = "",
    val aiStrategySummary: String = "",
    val aiPromptDirectives: String = "",
    val aiEncouragement: String = "",
    val recommendedFocusSkill: String = "",
    val strategyVersion: Long = 0L,
    val xpTotal: Long = 0L,
    val activeDateKeys: List<String> = emptyList(),
    val reminderEnabled: Boolean = false,
    val reminderHour: Long = 19L,
    val russianLevels: Map<String, Long> = SkillLevelMaps.toLongMap(SkillLevelMaps.defaultMap(30)),
    val frenchLevels: Map<String, Long> = SkillLevelMaps.toLongMap(SkillLevelMaps.defaultMap(30)),
    val onboardingDone: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun currentLanguage(): StudyLanguage = StudyLanguage.fromCode(activeLanguage)

    fun levelsFor(language: StudyLanguage): Map<String, Int> = when (language) {
        StudyLanguage.RUSSIAN -> SkillLevelMaps.normalize(russianLevels)
        StudyLanguage.FRENCH -> SkillLevelMaps.normalize(frenchLevels)
    }
}

@Keep
@IgnoreExtraProperties
data class DailyLesson(
    @DocumentId val id: String = "",
    val userId: String = "",
    val language: String = "ru",
    val dateKey: String = "",
    val topicTitle: String = "",
    val topicSummary: String = "",
    val targetCefrSummary: String = "",
    val focusSkills: List<String> = emptyList(),
    val estimatedMinutes: Long = 15L,
    val status: String = "generated",
    val completedSections: List<String> = emptyList(),
    val readingPassage: Map<String, Any> = emptyMap(),
    val listeningExercise: Map<String, Any> = emptyMap(),
    val grammarFocus: Map<String, Any> = emptyMap(),
    val writingPrompt: Map<String, Any> = emptyMap(),
    val speakingPrompt: Map<String, Any> = emptyMap(),
    val challengingItems: List<Map<String, Any>> = emptyList(),
    val writingScore: Long? = null,
    val speakingScore: Long? = null,
    val overallScore: Long? = null,
    val userWritingSubmission: String = "",
    val userWritingFeedback: String = "",
    val userSpeakingTranscript: String = "",
    val userSpeakingFeedback: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun reading(): ReadingPassage = ReadingPassage.fromMap(readingPassage)
    fun listening(): ListeningExercise = ListeningExercise.fromMap(listeningExercise)
    fun grammar(): GrammarFocus = GrammarFocus.fromMap(grammarFocus)
    fun writing(): WritingPrompt = WritingPrompt.fromMap(writingPrompt)
    fun speaking(): SpeakingPrompt = SpeakingPrompt.fromMap(speakingPrompt)
    fun extractedItems(): List<ChallengingItem> = challengingItems.map { ChallengingItem.fromMap(it) }
    fun studyLanguage(): StudyLanguage = StudyLanguage.fromCode(language)
}

@Keep
@IgnoreExtraProperties
data class ReviewCard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val language: String = "ru",
    val cardType: String = "vocab",
    val skillType: String = "vocabulary",
    val term: String = "",
    val transliteration: String = "",
    val meaning: String = "",
    val exampleSentence: String = "",
    val grammarNote: String = "",
    val sourceLessonId: String = "",
    val sourceTopic: String = "",
    val easeFactor: Double = 2.5,
    val intervalDays: Long = 0L,
    val repetitions: Long = 0L,
    val lapses: Long = 0L,
    val dueAtMillis: Long = 0L,
    val lastRating: String = "new",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isDue(nowMillis: Long = System.currentTimeMillis()): Boolean = dueAtMillis <= nowMillis
    fun studyLanguage(): StudyLanguage = StudyLanguage.fromCode(language)
    fun skill(): SkillType = SkillType.fromKey(skillType)
}

@Keep
@IgnoreExtraProperties
data class ReviewSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val language: String = "ru",
    val dateKey: String = "",
    val totalQuestions: Long = 0L,
    val correctCount: Long = 0L,
    val cardIdsReviewed: List<String> = emptyList(),
    val accuracyPercent: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
data class ReadingPassage(
    val title: String = "",
    val text: String = "",
    val transliteration: String = "",
    val translation: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "title" to title.take(160),
        "text" to text.take(1800),
        "transliteration" to transliteration.take(1800),
        "translation" to translation.take(1800),
        "question" to question.take(400),
        "options" to options.take(4).map { it.take(200) },
        "correctIndex" to correctIndex.coerceIn(0, 3),
        "explanation" to explanation.take(500)
    )

    companion object {
        fun fromMap(map: Map<String, Any>): ReadingPassage = ReadingPassage(
            title = map["title"] as? String ?: "",
            text = map["text"] as? String ?: "",
            transliteration = map["transliteration"] as? String ?: "",
            translation = map["translation"] as? String ?: "",
            question = map["question"] as? String ?: "",
            options = stringListFrom(map["options"]),
            correctIndex = ((map["correctIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, 3),
            explanation = map["explanation"] as? String ?: ""
        )
    }
}

@Keep
data class ListeningExercise(
    val title: String = "",
    val script: String = "",
    val transliteration: String = "",
    val translation: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "title" to title.take(160),
        "script" to script.take(1400),
        "transliteration" to transliteration.take(1400),
        "translation" to translation.take(1400),
        "question" to question.take(400),
        "options" to options.take(4).map { it.take(200) },
        "correctIndex" to correctIndex.coerceIn(0, 3),
        "explanation" to explanation.take(500)
    )

    companion object {
        fun fromMap(map: Map<String, Any>): ListeningExercise = ListeningExercise(
            title = map["title"] as? String ?: "",
            script = map["script"] as? String ?: "",
            transliteration = map["transliteration"] as? String ?: "",
            translation = map["translation"] as? String ?: "",
            question = map["question"] as? String ?: "",
            options = stringListFrom(map["options"]),
            correctIndex = ((map["correctIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, 3),
            explanation = map["explanation"] as? String ?: ""
        )
    }
}

@Keep
data class GrammarFocus(
    val conceptTitle: String = "",
    val explanation: String = "",
    val exampleOriginal: String = "",
    val exampleTransliteration: String = "",
    val exampleTranslation: String = "",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val feedback: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "conceptTitle" to conceptTitle.take(160),
        "explanation" to explanation.take(1200),
        "exampleOriginal" to exampleOriginal.take(500),
        "exampleTransliteration" to exampleTransliteration.take(500),
        "exampleTranslation" to exampleTranslation.take(500),
        "prompt" to prompt.take(400),
        "options" to options.take(4).map { it.take(200) },
        "correctIndex" to correctIndex.coerceIn(0, 3),
        "feedback" to feedback.take(500)
    )

    companion object {
        fun fromMap(map: Map<String, Any>): GrammarFocus = GrammarFocus(
            conceptTitle = map["conceptTitle"] as? String ?: "",
            explanation = map["explanation"] as? String ?: "",
            exampleOriginal = map["exampleOriginal"] as? String ?: "",
            exampleTransliteration = map["exampleTransliteration"] as? String ?: "",
            exampleTranslation = map["exampleTranslation"] as? String ?: "",
            prompt = map["prompt"] as? String ?: "",
            options = stringListFrom(map["options"]),
            correctIndex = ((map["correctIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, 3),
            feedback = map["feedback"] as? String ?: ""
        )
    }
}

@Keep
data class WritingPrompt(
    val instruction: String = "",
    val targetLevel: String = "A1",
    val hint: String = "",
    val sampleAnswer: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "instruction" to instruction.take(600),
        "targetLevel" to targetLevel.take(16),
        "hint" to hint.take(400),
        "sampleAnswer" to sampleAnswer.take(800)
    )

    companion object {
        fun fromMap(map: Map<String, Any>): WritingPrompt = WritingPrompt(
            instruction = map["instruction"] as? String ?: "",
            targetLevel = map["targetLevel"] as? String ?: "A1",
            hint = map["hint"] as? String ?: "",
            sampleAnswer = map["sampleAnswer"] as? String ?: ""
        )
    }
}

@Keep
data class SpeakingPrompt(
    val instruction: String = "",
    val targetPhrase: String = "",
    val transliteration: String = "",
    val translation: String = "",
    val phoneticTip: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "instruction" to instruction.take(600),
        "targetPhrase" to targetPhrase.take(500),
        "transliteration" to transliteration.take(500),
        "translation" to translation.take(500),
        "phoneticTip" to phoneticTip.take(500)
    )

    companion object {
        fun fromMap(map: Map<String, Any>): SpeakingPrompt = SpeakingPrompt(
            instruction = map["instruction"] as? String ?: "",
            targetPhrase = map["targetPhrase"] as? String ?: "",
            transliteration = map["transliteration"] as? String ?: "",
            translation = map["translation"] as? String ?: "",
            phoneticTip = map["phoneticTip"] as? String ?: ""
        )
    }
}

@Keep
data class ChallengingItem(
    val cardType: String = "vocab",
    val skillType: String = "vocabulary",
    val term: String = "",
    val transliteration: String = "",
    val meaning: String = "",
    val exampleSentence: String = "",
    val grammarNote: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "cardType" to normalizeCardType(cardType),
        "skillType" to SkillType.fromKey(skillType).key,
        "term" to term.take(240),
        "transliteration" to transliteration.take(240),
        "meaning" to meaning.take(400),
        "exampleSentence" to exampleSentence.take(500),
        "grammarNote" to grammarNote.take(600)
    )

    companion object {
        private fun normalizeCardType(raw: String): String =
            if (raw in setOf("vocab", "phrase", "grammar")) raw else "vocab"

        fun fromMap(map: Map<String, Any>): ChallengingItem = ChallengingItem(
            cardType = normalizeCardType(map["cardType"] as? String ?: "vocab"),
            skillType = map["skillType"] as? String ?: "vocabulary",
            term = map["term"] as? String ?: "",
            transliteration = map["transliteration"] as? String ?: "",
            meaning = map["meaning"] as? String ?: "",
            exampleSentence = map["exampleSentence"] as? String ?: "",
            grammarNote = map["grammarNote"] as? String ?: ""
        )
    }
}

private fun stringListFrom(raw: Any?): List<String> =
    (raw as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
