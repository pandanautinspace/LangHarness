package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ChallengingItem
import com.example.data.model.DailyLesson
import com.example.data.model.GeneratedLessonDraft
import com.example.data.model.ReviewCard
import com.example.data.model.ReviewRating
import com.example.data.model.ReviewSession
import com.example.data.model.SkillLevelMaps
import com.example.data.model.SkillType
import com.example.data.model.Sm2Scheduler
import com.example.data.model.StudyLanguage
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class LearningRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your learning progress.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun lessonsCol(uid: String) = userDoc(uid).collection("lessons")
    private fun reviewCardsCol(uid: String) = userDoc(uid).collection("reviewCards")
    private fun reviewSessionsCol(uid: String) = userDoc(uid).collection("reviewSessions")

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeLessons(): Flow<List<DailyLesson>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/lessons"
        emitAll(
            lessonsCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DailyLesson::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeReviewCards(): Flow<List<ReviewCard>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/reviewCards"
        emitAll(
            reviewCardsCol(uid)
                .orderBy("dueAtMillis", Query.Direction.ASCENDING)
                .limit(200)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ReviewCard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeReviewSessions(): Flow<List<ReviewSession>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/reviewSessions"
        emitAll(
            reviewSessionsCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ReviewSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        uid: String,
        error: Throwable,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun ensureUserProfile(displayName: String): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "activeLanguage" to StudyLanguage.RUSSIAN.code,
                    "dailyGoalMinutes" to 15,
                    "showTransliteration" to true,
                    "showStressMarks" to true,
                    "interests" to listOf("Travel", "Café & Food", "Culture"),
                    "streakCount" to 0,
                    "longestStreak" to 0,
                    "totalLessonsCompleted" to 0,
                    "totalReviewsCompleted" to 0,
                    "lastCompletedDateKey" to "",
                    "aiStrategySummary" to "",
                    "aiPromptDirectives" to "",
                    "aiEncouragement" to "",
                    "recommendedFocusSkill" to "",
                    "strategyVersion" to 0,
                    "xpTotal" to 0,
                    "activeDateKeys" to emptyList<String>(),
                    "reminderEnabled" to false,
                    "reminderHour" to 19,
                    "russianLevels" to SkillLevelMaps.defaultMap(30),
                    "frenchLevels" to SkillLevelMaps.defaultMap(30),
                    "onboardingDone" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeOnboarding(
        activeLanguage: StudyLanguage,
        dailyGoalMinutes: Int,
        showTransliteration: Boolean,
        showStressMarks: Boolean,
        interests: List<String>,
        russianLevels: Map<String, Int>,
        frenchLevels: Map<String, Int>
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val payload = mapOf(
                "activeLanguage" to activeLanguage.code,
                "dailyGoalMinutes" to dailyGoalMinutes.coerceIn(5, 60),
                "showTransliteration" to showTransliteration,
                "showStressMarks" to showStressMarks,
                "interests" to interests.take(12).map { it.take(40) },
                "russianLevels" to russianLevels.mapValues { it.value.coerceIn(0, 600) },
                "frenchLevels" to frenchLevels.mapValues { it.value.coerceIn(0, 600) },
                "onboardingDone" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateActiveLanguage(language: StudyLanguage): Result<Unit> =
        updateProfileFields(mapOf("activeLanguage" to language.code))

    suspend fun updatePreferences(
        dailyGoalMinutes: Int,
        showTransliteration: Boolean,
        showStressMarks: Boolean,
        interests: List<String>
    ): Result<Unit> = updateProfileFields(
        mapOf(
            "dailyGoalMinutes" to dailyGoalMinutes.coerceIn(5, 60),
            "showTransliteration" to showTransliteration,
            "showStressMarks" to showStressMarks,
            "interests" to interests.take(12).map { it.take(40) }
        )
    )

    suspend fun updateSkillLevels(
        language: StudyLanguage,
        newLevels: Map<String, Int>
    ): Result<Unit> {
        val fieldName = if (language == StudyLanguage.RUSSIAN) "russianLevels" else "frenchLevels"
        val sanitized = SkillType.entries.associate { skill ->
            skill.key to (newLevels[skill.key] ?: 30).coerceIn(0, 600)
        }
        return updateProfileFields(mapOf(fieldName to sanitized))
    }

    suspend fun saveAiStrategy(
        strategySummary: String,
        promptDirectives: String,
        encouragement: String,
        recommendedFocusSkill: String,
        nextVersion: Long
    ): Result<Unit> = updateProfileFields(
        mapOf(
            "aiStrategySummary" to strategySummary.take(1000),
            "aiPromptDirectives" to promptDirectives.take(1500),
            "aiEncouragement" to encouragement.take(500),
            "recommendedFocusSkill" to recommendedFocusSkill.take(40),
            "strategyVersion" to nextVersion.coerceIn(0L, 10000L)
        )
    )

    suspend fun updatePromptDirectives(directives: String): Result<Unit> =
        updateProfileFields(mapOf("aiPromptDirectives" to directives.take(1500)))

    suspend fun updateReminderSettings(enabled: Boolean, hour: Int): Result<Unit> =
        updateProfileFields(
            mapOf(
                "reminderEnabled" to enabled,
                "reminderHour" to hour.coerceIn(0, 23)
            )
        )

    private suspend fun updateProfileFields(fields: Map<String, Any>): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveGeneratedLessonAndExtractCards(
        draft: GeneratedLessonDraft,
        forceExtraId: Boolean = false
    ): Result<String> {
        var docPath = "users/unauthenticated/lessons"
        return try {
            val uid = requireUserId()
            val baseId = "${draft.language.code}_${draft.dateKey}"
            val lessonId = if (forceExtraId) {
                "${baseId}_${System.currentTimeMillis() % 100000}"
            } else {
                baseId
            }
            val lessonRef = lessonsCol(uid).document(lessonId)
            docPath = lessonRef.path

            val lessonPayload = mapOf(
                "userId" to uid,
                "language" to draft.language.code,
                "dateKey" to draft.dateKey.take(16),
                "topicTitle" to draft.topicTitle.take(160),
                "topicSummary" to draft.topicSummary.take(600),
                "targetCefrSummary" to draft.targetCefrSummary.take(160),
                "focusSkills" to draft.focusSkills.take(6),
                "estimatedMinutes" to draft.estimatedMinutes.coerceIn(1, 60),
                "status" to "generated",
                "completedSections" to emptyList<String>(),
                "readingPassage" to draft.readingPassage.toMap(),
                "listeningExercise" to draft.listeningExercise.toMap(),
                "grammarFocus" to draft.grammarFocus.toMap(),
                "writingPrompt" to draft.writingPrompt.toMap(),
                "speakingPrompt" to draft.speakingPrompt.toMap(),
                "challengingItems" to draft.challengingItems.take(12).map { it.toMap() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            lessonRef.set(lessonPayload).await()

            // Extract challenging vocab/phrases/grammar into the SM-2 review deck (deduplicated by term hash)
            val nowMillis = System.currentTimeMillis()
            draft.challengingItems.take(12).forEach { item ->
                if (item.term.isNotBlank() && item.meaning.isNotBlank()) {
                    val cardId = stableCardId(draft.language.code, item.term)
                    val cardRef = reviewCardsCol(uid).document(cardId)
                    val existing = cardRef.get().await()
                    if (!existing.exists()) {
                        val cardPayload = buildNewReviewCardMap(
                            uid = uid,
                            language = draft.language,
                            item = item,
                            sourceLessonId = lessonId,
                            sourceTopic = draft.topicTitle,
                            dueAtMillis = nowMillis
                        )
                        cardRef.set(cardPayload).await()
                    }
                }
            }

            Result.success(lessonId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markSectionCompleted(
        lessonId: String,
        currentSections: List<String>,
        sectionKey: String,
        currentStatus: String
    ): Result<Unit> {
        if (currentStatus == "completed") return Result.success(Unit)
        var docPath = "users/unauthenticated/lessons/$lessonId"
        return try {
            val uid = requireUserId()
            val ref = lessonsCol(uid).document(lessonId)
            docPath = ref.path
            val updated = (currentSections + sectionKey).distinct().take(8)
            val nextStatus = if (currentStatus == "generated") "in_progress" else currentStatus
            ref.update(
                mapOf(
                    "status" to nextStatus,
                    "completedSections" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWritingEvaluation(
        lessonId: String,
        submission: String,
        score: Int,
        feedback: String,
        currentSections: List<String>,
        currentStatus: String
    ): Result<Unit> {
        var docPath = "users/unauthenticated/lessons/$lessonId"
        return try {
            val uid = requireUserId()
            val ref = lessonsCol(uid).document(lessonId)
            docPath = ref.path
            val fields = mutableMapOf<String, Any>(
                "writingScore" to score.coerceIn(0, 100),
                "userWritingSubmission" to submission.take(2000),
                "userWritingFeedback" to feedback.take(2500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (currentStatus != "completed") {
                fields["status"] = "in_progress"
                fields["completedSections"] = (currentSections + "writing").distinct().take(8)
            }
            ref.update(fields).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSpeakingEvaluation(
        lessonId: String,
        transcript: String,
        score: Int,
        feedback: String,
        currentSections: List<String>,
        currentStatus: String
    ): Result<Unit> {
        var docPath = "users/unauthenticated/lessons/$lessonId"
        return try {
            val uid = requireUserId()
            val ref = lessonsCol(uid).document(lessonId)
            docPath = ref.path
            val fields = mutableMapOf<String, Any>(
                "speakingScore" to score.coerceIn(0, 100),
                "userSpeakingTranscript" to transcript.take(1500),
                "userSpeakingFeedback" to feedback.take(2500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (currentStatus != "completed") {
                fields["status"] = "in_progress"
                fields["completedSections"] = (currentSections + "speaking").distinct().take(8)
            }
            ref.update(fields).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun completeLessonAndUpdateStats(
        profile: UserProfile,
        lesson: DailyLesson,
        skillGains: Map<String, Int>,
        overallScore: Int
    ): Result<Unit> {
        var docPath = "users/unauthenticated/lessons/${lesson.id}"
        return try {
            val uid = requireUserId()
            val lessonRef = lessonsCol(uid).document(lesson.id)
            val userRef = userDoc(uid)
            docPath = lessonRef.path

            val alreadyCompleted = lesson.status == "completed"
            val allSections = listOf("reading", "listening", "grammar", "writing", "speaking")
            val clampedScore = overallScore.coerceIn(0, 100)

            val batch = db.batch()
            if (!alreadyCompleted) {
                batch.update(
                    lessonRef,
                    mapOf(
                        "status" to "completed",
                        "completedSections" to allSections,
                        "overallScore" to clampedScore,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val today = todayDateKey()
                val yesterday = yesterdayDateKey()
                val newStreak = when (profile.lastCompletedDateKey) {
                    today -> maxOf(1L, profile.streakCount)
                    yesterday -> profile.streakCount + 1L
                    else -> 1L
                }
                val newLongest = maxOf(profile.longestStreak, newStreak)

                val lang = lesson.studyLanguage()
                val existingLevels = profile.levelsFor(lang)
                val updatedLevels = SkillType.entries.associate { skill ->
                    val current = existingLevels[skill.key] ?: 30
                    val gain = skillGains[skill.key] ?: 4
                    skill.key to (current + gain).coerceIn(0, 600)
                }
                val fieldName = if (lang == StudyLanguage.RUSSIAN) "russianLevels" else "frenchLevels"

                val updatedDates = (profile.activeDateKeys + today).distinct().takeLast(30)
                val xpGain = (50 + (clampedScore / 2)).toLong()
                batch.update(
                    userRef,
                    mapOf(
                        fieldName to updatedLevels,
                        "streakCount" to newStreak.coerceAtMost(10000L),
                        "longestStreak" to newLongest.coerceAtMost(10000L),
                        "totalLessonsCompleted" to (profile.totalLessonsCompleted + 1L).coerceAtMost(100000L),
                        "xpTotal" to (profile.xpTotal + xpGain).coerceAtMost(10000000L),
                        "activeDateKeys" to updatedDates,
                        "lastCompletedDateKey" to today,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addReviewCard(
        language: StudyLanguage,
        item: ChallengingItem,
        sourceLessonId: String,
        sourceTopic: String
    ): Result<Unit> {
        var docPath = "users/unauthenticated/reviewCards"
        return try {
            val uid = requireUserId()
            if (item.term.isBlank() || item.meaning.isBlank()) {
                return Result.failure(IllegalArgumentException("Card term and meaning cannot be blank."))
            }
            val cardId = stableCardId(language.code, item.term)
            val cardRef = reviewCardsCol(uid).document(cardId)
            docPath = cardRef.path
            val exists = cardRef.get().await().exists()
            if (!exists) {
                cardRef.set(
                    buildNewReviewCardMap(
                        uid = uid,
                        language = language,
                        item = item,
                        sourceLessonId = sourceLessonId,
                        sourceTopic = sourceTopic,
                        dueAtMillis = System.currentTimeMillis()
                    )
                ).await()
            } else {
                // Bring card back for immediate review since user struggled with it again
                cardRef.update(
                    mapOf(
                        "dueAtMillis" to System.currentTimeMillis(),
                        "lastRating" to ReviewRating.AGAIN.key,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordCardRating(card: ReviewCard, rating: ReviewRating): Result<Unit> {
        var docPath = "users/unauthenticated/reviewCards/${card.id}"
        return try {
            val uid = requireUserId()
            require(card.id.isNotBlank()) { "Card ID must not be blank." }
            val ref = reviewCardsCol(uid).document(card.id)
            docPath = ref.path
            val sm2 = Sm2Scheduler.schedule(
                currentEase = card.easeFactor,
                currentIntervalDays = card.intervalDays.toInt(),
                currentRepetitions = card.repetitions.toInt(),
                currentLapses = card.lapses.toInt(),
                rating = rating
            )
            ref.update(
                mapOf(
                    "easeFactor" to sm2.easeFactor,
                    "intervalDays" to sm2.intervalDays,
                    "repetitions" to sm2.repetitions,
                    "lapses" to sm2.lapses,
                    "dueAtMillis" to sm2.dueAtMillis,
                    "lastRating" to sm2.lastRating,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveReviewSession(
        profile: UserProfile,
        language: StudyLanguage,
        totalQuestions: Int,
        correctCount: Int,
        cardIds: List<String>,
        skillGains: Map<String, Int>
    ): Result<Unit> {
        var docPath = "users/unauthenticated/reviewSessions"
        return try {
            val uid = requireUserId()
            val safeTotal = totalQuestions.coerceIn(1, 30)
            val safeCorrect = correctCount.coerceIn(0, safeTotal)
            val accuracy = ((safeCorrect * 100.0) / safeTotal).toInt().coerceIn(0, 100)
            val sessionId = "rev_${language.code}_${System.currentTimeMillis()}"
            val sessionRef = reviewSessionsCol(uid).document(sessionId)
            docPath = sessionRef.path

            val batch = db.batch()
            batch.set(
                sessionRef,
                mapOf(
                    "userId" to uid,
                    "language" to language.code,
                    "dateKey" to todayDateKey(),
                    "totalQuestions" to safeTotal,
                    "correctCount" to safeCorrect,
                    "cardIdsReviewed" to cardIds.take(30),
                    "accuracyPercent" to accuracy,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val existingLevels = profile.levelsFor(language)
            val updatedLevels = SkillType.entries.associate { skill ->
                val current = existingLevels[skill.key] ?: 30
                val gain = skillGains[skill.key] ?: 0
                skill.key to (current + gain).coerceIn(0, 600)
            }
            val fieldName = if (language == StudyLanguage.RUSSIAN) "russianLevels" else "frenchLevels"

            val today = todayDateKey()
            val yesterday = yesterdayDateKey()
            val newStreak = when (profile.lastCompletedDateKey) {
                today -> maxOf(1L, profile.streakCount)
                yesterday -> profile.streakCount + 1L
                else -> 1L
            }
            val updatedDates = (profile.activeDateKeys + today).distinct().takeLast(30)
            val xpGain = (20 + safeCorrect * 6).toLong()
            batch.update(
                userDoc(uid),
                mapOf(
                    fieldName to updatedLevels,
                    "totalReviewsCompleted" to (profile.totalReviewsCompleted + safeTotal).coerceAtMost(1000000L),
                    "xpTotal" to (profile.xpTotal + xpGain).coerceAtMost(10000000L),
                    "activeDateKeys" to updatedDates,
                    "streakCount" to newStreak.coerceAtMost(10000L),
                    "longestStreak" to maxOf(profile.longestStreak, newStreak).coerceAtMost(10000L),
                    "lastCompletedDateKey" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReviewCard(cardId: String): Result<Unit> {
        var docPath = "users/unauthenticated/reviewCards/$cardId"
        return try {
            val uid = requireUserId()
            val ref = reviewCardsCol(uid).document(cardId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun buildNewReviewCardMap(
        uid: String,
        language: StudyLanguage,
        item: ChallengingItem,
        sourceLessonId: String,
        sourceTopic: String,
        dueAtMillis: Long
    ): Map<String, Any> {
        val safeType = if (item.cardType in setOf("vocab", "phrase", "grammar")) item.cardType else "vocab"
        val safeSkill = SkillType.fromKey(item.skillType).key
        return mapOf(
            "userId" to uid,
            "language" to language.code,
            "cardType" to safeType,
            "skillType" to safeSkill,
            "term" to item.term.take(240),
            "transliteration" to item.transliteration.take(240),
            "meaning" to item.meaning.take(400),
            "exampleSentence" to item.exampleSentence.take(500),
            "grammarNote" to item.grammarNote.take(600),
            "sourceLessonId" to sourceLessonId.take(128),
            "sourceTopic" to sourceTopic.take(160),
            "easeFactor" to 2.5,
            "intervalDays" to 0,
            "repetitions" to 0,
            "lapses" to 0,
            "dueAtMillis" to dueAtMillis,
            "lastRating" to "new",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun stableCardId(languageCode: String, term: String): String {
        val normalized = "${languageCode}_${term.trim().lowercase(Locale.ROOT)}"
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }.take(16)
        return "card_${languageCode}_$hex"
    }

    companion object {
        fun todayDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun yesterdayDateKey(): String {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -1)
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        }
    }
}
