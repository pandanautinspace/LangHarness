package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiLessonService
import com.example.data.firebase.LearningRepository
import com.example.data.model.AiStrategyEvolution
import com.example.data.model.AsyncActionState
import com.example.data.model.CefrLevel
import com.example.data.model.DailyLesson
import com.example.data.model.RealContentBreakdown
import com.example.data.model.ReviewCard
import com.example.data.model.ReviewQuiz
import com.example.data.model.ReviewRating
import com.example.data.model.ReviewSession
import com.example.data.model.SkillType
import com.example.data.model.SpeakingEvaluation
import com.example.data.model.StudyLanguage
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WritingEvaluation
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "LearningViewModel"

class LearningViewModel(
    private val repository: LearningRepository,
    private val aiService: GeminiLessonService,
    private val displayName: String
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile()
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load profile."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val lessonsState: StateFlow<List<DailyLesson>> = repository.observeLessons()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.e(TAG, "Error observing lessons", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val reviewCardsState: StateFlow<List<ReviewCard>> = repository.observeReviewCards()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.e(TAG, "Error observing review cards", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val reviewSessionsState: StateFlow<List<ReviewSession>> = repository.observeReviewSessions()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.e(TAG, "Error observing review sessions", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _lessonGenState = MutableStateFlow<AsyncActionState<String>>(AsyncActionState.Idle)
    val lessonGenState: StateFlow<AsyncActionState<String>> = _lessonGenState.asStateFlow()

    private val _writingEvalState = MutableStateFlow<AsyncActionState<WritingEvaluation>>(AsyncActionState.Idle)
    val writingEvalState: StateFlow<AsyncActionState<WritingEvaluation>> = _writingEvalState.asStateFlow()

    private val _speakingEvalState = MutableStateFlow<AsyncActionState<SpeakingEvaluation>>(AsyncActionState.Idle)
    val speakingEvalState: StateFlow<AsyncActionState<SpeakingEvaluation>> = _speakingEvalState.asStateFlow()

    private val _quizGenState = MutableStateFlow<AsyncActionState<ReviewQuiz>>(AsyncActionState.Idle)
    val quizGenState: StateFlow<AsyncActionState<ReviewQuiz>> = _quizGenState.asStateFlow()

    private val _strategyState = MutableStateFlow<AsyncActionState<AiStrategyEvolution>>(AsyncActionState.Idle)
    val strategyState: StateFlow<AsyncActionState<AiStrategyEvolution>> = _strategyState.asStateFlow()

    private val _breakdownState = MutableStateFlow<AsyncActionState<RealContentBreakdown>>(AsyncActionState.Idle)
    val breakdownState: StateFlow<AsyncActionState<RealContentBreakdown>> = _breakdownState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(displayName)
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Could not initialize profile."
                }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun resetLessonGenState() {
        _lessonGenState.value = AsyncActionState.Idle
    }

    fun resetEvaluations() {
        _writingEvalState.value = AsyncActionState.Idle
        _speakingEvalState.value = AsyncActionState.Idle
    }

    fun resetQuizGenState() {
        _quizGenState.value = AsyncActionState.Idle
    }

    fun switchLanguage(language: StudyLanguage) {
        viewModelScope.launch {
            repository.updateActiveLanguage(language)
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Failed to switch language." }
        }
    }

    fun completeOnboarding(
        activeLanguage: StudyLanguage,
        dailyGoalMinutes: Int,
        showTransliteration: Boolean,
        showStressMarks: Boolean,
        interests: List<String>,
        russianLevels: Map<String, Int>,
        frenchLevels: Map<String, Int>
    ) {
        viewModelScope.launch {
            repository.completeOnboarding(
                activeLanguage = activeLanguage,
                dailyGoalMinutes = dailyGoalMinutes,
                showTransliteration = showTransliteration,
                showStressMarks = showStressMarks,
                interests = interests,
                russianLevels = russianLevels,
                frenchLevels = frenchLevels
            ).onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Could not save your preferences."
            }
        }
    }

    fun updatePreferences(
        dailyGoalMinutes: Int,
        showTransliteration: Boolean,
        showStressMarks: Boolean,
        interests: List<String>
    ) {
        viewModelScope.launch {
            repository.updatePreferences(
                dailyGoalMinutes = dailyGoalMinutes,
                showTransliteration = showTransliteration,
                showStressMarks = showStressMarks,
                interests = interests
            ).onSuccess {
                _toastMessage.value = "Preferences saved."
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Could not save preferences."
            }
        }
    }

    fun updateSkillLevels(language: StudyLanguage, levels: Map<String, Int>) {
        viewModelScope.launch {
            repository.updateSkillLevels(language, levels)
                .onSuccess {
                    _toastMessage.value = "${language.displayName} skill levels updated."
                }
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Failed to update levels."
                }
        }
    }

    fun generateDailyLesson(profile: UserProfile, forceExtra: Boolean = false) {
        if (_lessonGenState.value is AsyncActionState.Loading) return
        val language = profile.currentLanguage()
        val dateKey = LearningRepository.todayDateKey()
        val levels = profile.levelsFor(language)
        val pastTopics = lessonsState.value
            .filter { it.language == language.code }
            .map { it.topicTitle }
        val dueTerms = reviewCardsState.value
            .filter { it.language == language.code && it.isDue() }
            .take(5)
            .map { it.term }

        viewModelScope.launch {
            _lessonGenState.value = AsyncActionState.Loading
            try {
                val draft = aiService.generateDailyLesson(
                    language = language,
                    dateKey = dateKey,
                    levels = levels,
                    interests = profile.interests,
                    dailyGoalMinutes = profile.dailyGoalMinutes.toInt(),
                    showStressMarks = profile.showStressMarks,
                    pastTopics = pastTopics,
                    dueReviewTerms = dueTerms,
                    customPromptDirectives = profile.aiPromptDirectives
                )
                val saved = repository.saveGeneratedLessonAndExtractCards(draft, forceExtraId = forceExtra)
                saved.onSuccess { lessonId ->
                    _lessonGenState.value = AsyncActionState.Success(lessonId)
                }.onFailure { e ->
                    _lessonGenState.value = AsyncActionState.Error(
                        e.localizedMessage ?: "Lesson generated but failed to save."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Lesson generation timed out", e)
                _lessonGenState.value = AsyncActionState.Error(
                    "Lesson generation timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Lesson generation failed", e)
                _lessonGenState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "Failed to generate lesson with Gemini."
                )
            }
        }
    }

    fun markSectionCompleted(lesson: DailyLesson, sectionKey: String) {
        viewModelScope.launch {
            repository.markSectionCompleted(
                lessonId = lesson.id,
                currentSections = lesson.completedSections,
                sectionKey = sectionKey,
                currentStatus = lesson.status
            )
        }
    }

    fun evaluateWriting(profile: UserProfile, lesson: DailyLesson, submission: String) {
        if (submission.isBlank()) {
            _toastMessage.value = "Write a short response first."
            return
        }
        val language = lesson.studyLanguage()
        val writingLevel = CefrLevel.fromScore(profile.levelsFor(language)[SkillType.WRITING.key] ?: 30)
        val prompt = lesson.writing()
        viewModelScope.launch {
            _writingEvalState.value = AsyncActionState.Loading
            try {
                val eval = aiService.evaluateWriting(
                    language = language,
                    writingLevel = writingLevel,
                    promptInstruction = prompt.instruction,
                    sampleAnswer = prompt.sampleAnswer,
                    learnerSubmission = submission.trim(),
                    customPromptDirectives = profile.aiPromptDirectives
                )
                _writingEvalState.value = AsyncActionState.Success(eval)
                repository.saveWritingEvaluation(
                    lessonId = lesson.id,
                    submission = submission.trim(),
                    score = eval.score,
                    feedback = buildString {
                        append(eval.feedback)
                        if (eval.correctedText.isNotBlank()) append("\n\nSuggested: ${eval.correctedText}")
                        if (eval.naturalTip.isNotBlank()) append("\n\nTip: ${eval.naturalTip}")
                    },
                    currentSections = lesson.completedSections,
                    currentStatus = lesson.status
                )
                // Save extracted mistake/upgrade cards straight to SRS deck!
                eval.newCards.forEach { item ->
                    repository.addReviewCard(
                        language = language,
                        item = item,
                        sourceLessonId = lesson.id,
                        sourceTopic = "${lesson.topicTitle} (Writing)"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Writing eval timed out", e)
                _writingEvalState.value = AsyncActionState.Error("Evaluation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Writing eval failed", e)
                _writingEvalState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "Failed to evaluate writing."
                )
            }
        }
    }

    fun evaluateSpeakingAudio(profile: UserProfile, lesson: DailyLesson, wavBytes: ByteArray) {
        if (wavBytes.isEmpty()) {
            _toastMessage.value = "Record your voice first."
            return
        }
        val language = lesson.studyLanguage()
        val speakingLevel = CefrLevel.fromScore(profile.levelsFor(language)[SkillType.SPEAKING.key] ?: 30)
        val prompt = lesson.speaking()
        viewModelScope.launch {
            _speakingEvalState.value = AsyncActionState.Loading
            try {
                val eval = aiService.evaluateSpeakingAudio(
                    language = language,
                    speakingLevel = speakingLevel,
                    targetPhrase = prompt.targetPhrase,
                    wavAudioBytes = wavBytes,
                    customPromptDirectives = profile.aiPromptDirectives
                )
                _speakingEvalState.value = AsyncActionState.Success(eval)
                repository.saveSpeakingEvaluation(
                    lessonId = lesson.id,
                    transcript = eval.heardTranscript.ifBlank { "(audio recording)" },
                    score = eval.score,
                    feedback = formatSpeakingFeedback(eval),
                    currentSections = lesson.completedSections,
                    currentStatus = lesson.status
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio speaking eval timed out", e)
                _speakingEvalState.value = AsyncActionState.Error("Evaluation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio speaking eval failed", e)
                _speakingEvalState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "Failed to evaluate recorded audio."
                )
            }
        }
    }

    fun evaluateSpeaking(profile: UserProfile, lesson: DailyLesson, transcript: String) {
        if (transcript.isBlank()) {
            _toastMessage.value = "Record your voice or type your phrase first."
            return
        }
        val language = lesson.studyLanguage()
        val speakingLevel = CefrLevel.fromScore(profile.levelsFor(language)[SkillType.SPEAKING.key] ?: 30)
        val prompt = lesson.speaking()
        viewModelScope.launch {
            _speakingEvalState.value = AsyncActionState.Loading
            try {
                val eval = aiService.evaluateSpeaking(
                    language = language,
                    speakingLevel = speakingLevel,
                    targetPhrase = prompt.targetPhrase,
                    spokenTranscript = transcript.trim(),
                    customPromptDirectives = profile.aiPromptDirectives
                )
                _speakingEvalState.value = AsyncActionState.Success(eval)
                repository.saveSpeakingEvaluation(
                    lessonId = lesson.id,
                    transcript = transcript.trim(),
                    score = eval.score,
                    feedback = formatSpeakingFeedback(eval),
                    currentSections = lesson.completedSections,
                    currentStatus = lesson.status
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Speaking eval timed out", e)
                _speakingEvalState.value = AsyncActionState.Error("Evaluation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Speaking eval failed", e)
                _speakingEvalState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "Failed to evaluate speaking."
                )
            }
        }
    }

    private fun formatSpeakingFeedback(eval: SpeakingEvaluation): String = buildString {
        append("Pronunciation ${eval.pronunciationScore}% • Accuracy ${eval.accuracyScore}% • Fluency ${eval.fluencyScore}%\n\n")
        append(eval.feedback)
        if (eval.wordIssues.isNotEmpty()) {
            append("\n\nWord notes:\n")
            eval.wordIssues.forEach { append("• $it\n") }
        }
        if (eval.pronunciationTip.isNotBlank()) append("\nTip: ${eval.pronunciationTip}")
    }

    fun completeLesson(
        profile: UserProfile,
        lesson: DailyLesson,
        readingCorrect: Boolean,
        listeningCorrect: Boolean,
        grammarCorrect: Boolean
    ) {
        val writingScore = (lesson.writingScore ?: 70L).toInt()
        val speakingScore = (lesson.speakingScore ?: 70L).toInt()
        val quizAvg = (listOf(readingCorrect, listeningCorrect, grammarCorrect).count { it } * 100) / 3
        val overall = ((quizAvg + writingScore + speakingScore) / 3).coerceIn(0, 100)

        val gains = mapOf(
            SkillType.READING.key to if (readingCorrect) 14 else 6,
            SkillType.LISTENING.key to if (listeningCorrect) 14 else 6,
            SkillType.GRAMMAR.key to if (grammarCorrect) 14 else 6,
            SkillType.WRITING.key to ((writingScore / 100f) * 16).toInt().coerceIn(5, 18),
            SkillType.SPEAKING.key to ((speakingScore / 100f) * 16).toInt().coerceIn(5, 18),
            SkillType.VOCABULARY.key to 10
        )

        viewModelScope.launch {
            repository.completeLessonAndUpdateStats(profile, lesson, gains, overall)
                .onSuccess {
                    _toastMessage.value = "Lesson complete! Score: $overall% • Skills updated."
                }
                .onFailure { e ->
                    _toastMessage.value = e.localizedMessage ?: "Could not save lesson completion."
                }
        }
    }

    fun generateQuickFireQuiz(profile: UserProfile) {
        val language = profile.currentLanguage()
        val langCards = reviewCardsState.value.filter { it.language == language.code }
        val due = langCards.filter { it.isDue() }.ifEmpty {
            // Fall back to weakest / lowest-interval cards when practicing early
            langCards.sortedWith(compareBy<ReviewCard> { it.intervalDays }.thenByDescending { it.lapses })
        }.take(6)

        if (due.isEmpty()) {
            _quizGenState.value = AsyncActionState.Error(
                "Generate and study a ${language.displayName} lesson first so words and grammar can be added to your deck."
            )
            return
        }

        viewModelScope.launch {
            _quizGenState.value = AsyncActionState.Loading
            try {
                val quiz = aiService.generateQuickFireQuiz(
                    language = language,
                    levels = profile.levelsFor(language),
                    dueCards = due,
                    customPromptDirectives = profile.aiPromptDirectives
                )
                if (quiz.questions.isEmpty()) {
                    _quizGenState.value = AsyncActionState.Error("Could not create quiz questions. Try again.")
                } else {
                    _quizGenState.value = AsyncActionState.Success(quiz)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Quiz generation timed out", e)
                _quizGenState.value = AsyncActionState.Error("Quiz generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quiz generation failed", e)
                _quizGenState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "Failed to generate quick-fire quiz."
                )
            }
        }
    }

    fun rateCard(card: ReviewCard, rating: ReviewRating) {
        viewModelScope.launch {
            repository.recordCardRating(card, rating)
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not update card schedule." }
        }
    }

    fun finishQuickFireQuiz(
        profile: UserProfile,
        language: StudyLanguage,
        totalQuestions: Int,
        correctCount: Int,
        cardIds: List<String>,
        skillsPracticed: List<String>
    ) {
        val counts = skillsPracticed.groupingBy { it }.eachCount()
        val gains = counts.mapValues { (_, count) -> (count * 4).coerceAtMost(14) }
        viewModelScope.launch {
            repository.saveReviewSession(
                profile = profile,
                language = language,
                totalQuestions = totalQuestions,
                correctCount = correctCount,
                cardIds = cardIds,
                skillGains = gains
            ).onSuccess {
                _toastMessage.value = "Quick-fire review saved! $correctCount/$totalQuestions correct."
            }.onFailure { e ->
                _toastMessage.value = e.localizedMessage ?: "Could not save review session."
            }
        }
    }

    fun deleteCard(cardId: String) {
        viewModelScope.launch {
            repository.deleteReviewCard(cardId)
                .onSuccess { _toastMessage.value = "Removed from review deck." }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Could not delete card." }
        }
    }

    fun evolveStrategy(profile: UserProfile) {
        if (_strategyState.value is AsyncActionState.Loading) return
        val recentSummaries = lessonsState.value.take(6).map { lesson ->
            val scoreText = lesson.overallScore?.let { "$it%" } ?: lesson.status
            "${lesson.language.uppercase()}: ${lesson.topicTitle} ($scoreText)"
        }
        val highLapses = reviewCardsState.value
            .sortedByDescending { it.lapses }
            .filter { it.lapses > 0 }
            .take(6)
            .map { "${it.term} (${it.language})" }
        val avgAcc = if (reviewSessionsState.value.isEmpty()) 0
        else reviewSessionsState.value.map { it.accuracyPercent }.average().toInt()

        viewModelScope.launch {
            _strategyState.value = AsyncActionState.Loading
            try {
                val evolved = aiService.evolveLearningStrategy(
                    streakCount = profile.streakCount,
                    totalLessons = profile.totalLessonsCompleted,
                    russianLevels = profile.levelsFor(StudyLanguage.RUSSIAN),
                    frenchLevels = profile.levelsFor(StudyLanguage.FRENCH),
                    interests = profile.interests,
                    recentLessonSummaries = recentSummaries,
                    highLapseTerms = highLapses,
                    avgQuizAccuracy = avgAcc,
                    previousDirectives = profile.aiPromptDirectives
                )
                repository.saveAiStrategy(
                    strategySummary = evolved.strategySummary,
                    promptDirectives = evolved.promptDirectives,
                    encouragement = evolved.encouragement,
                    recommendedFocusSkill = evolved.recommendedFocusSkill,
                    nextVersion = profile.strategyVersion + 1L
                )
                _strategyState.value = AsyncActionState.Success(evolved)
                _toastMessage.value = "AI strategy evolved to v${profile.strategyVersion + 1}!"
            } catch (e: TimeoutCancellationException) {
                _strategyState.value = AsyncActionState.Error("Strategy update timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Strategy evolution failed", e)
                _strategyState.value = AsyncActionState.Error(e.localizedMessage ?: "Failed to evolve strategy.")
            }
        }
    }

    fun savePromptDirectives(directives: String) {
        viewModelScope.launch {
            repository.updatePromptDirectives(directives)
                .onSuccess { _toastMessage.value = "Custom AI prompt directives saved." }
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Failed to save directives." }
        }
    }

    fun saveReminderSettings(enabled: Boolean, hour: Int) {
        viewModelScope.launch {
            repository.updateReminderSettings(enabled, hour)
                .onFailure { e -> _toastMessage.value = e.localizedMessage ?: "Failed to save reminder setting." }
        }
    }

    fun breakdownRealContent(profile: UserProfile, pastedText: String, topicIdea: String) {
        if (_breakdownState.value is AsyncActionState.Loading) return
        val language = profile.currentLanguage()
        val readingLevel = CefrLevel.fromScore(profile.levelsFor(language)[SkillType.READING.key] ?: 30)
        viewModelScope.launch {
            _breakdownState.value = AsyncActionState.Loading
            try {
                val breakdown = aiService.breakdownRealContent(
                    language = language,
                    readingLevel = readingLevel,
                    interests = profile.interests,
                    pastedText = pastedText.trim(),
                    topicIdea = topicIdea.trim(),
                    showStressMarks = profile.showStressMarks,
                    customPromptDirectives = profile.aiPromptDirectives
                )
                _breakdownState.value = AsyncActionState.Success(breakdown)
            } catch (e: TimeoutCancellationException) {
                _breakdownState.value = AsyncActionState.Error("Breakdown timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Content breakdown failed", e)
                _breakdownState.value = AsyncActionState.Error(e.localizedMessage ?: "Failed to break down content.")
            }
        }
    }

    fun saveBreakdownItemsToSrs(breakdown: RealContentBreakdown) {
        viewModelScope.launch {
            var added = 0
            breakdown.keyItems.forEach { item ->
                repository.addReviewCard(
                    language = breakdown.language,
                    item = item,
                    sourceLessonId = "passage_${System.currentTimeMillis() % 100000}",
                    sourceTopic = breakdown.title
                ).onSuccess { added++ }
            }
            _toastMessage.value = "Saved $added item(s) to your ${breakdown.language.displayName} SRS deck."
        }
    }

    fun resetBreakdownState() {
        _breakdownState.value = AsyncActionState.Idle
    }
}
