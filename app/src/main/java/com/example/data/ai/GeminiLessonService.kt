package com.example.data.ai

import android.util.Log
import com.example.data.model.AiStrategyEvolution
import com.example.data.model.CefrLevel
import com.example.data.model.ChallengingItem
import com.example.data.model.GeneratedLessonDraft
import com.example.data.model.GrammarFocus
import com.example.data.model.ListeningExercise
import com.example.data.model.ReadingPassage
import com.example.data.model.RealContentBreakdown
import com.example.data.model.ReviewCard
import com.example.data.model.ReviewQuiz
import com.example.data.model.ReviewQuizQuestion
import com.example.data.model.SentenceBreakdown
import com.example.data.model.SkillLevelMaps
import com.example.data.model.SkillType
import com.example.data.model.SpeakingEvaluation
import com.example.data.model.SpeakingPrompt
import com.example.data.model.StudyLanguage
import com.example.data.model.WritingEvaluation
import com.example.data.model.WritingPrompt
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiLessonService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiLessonService {

    // --- Schemas (Strict Schema.obj per Firebase AI Logic SDK) ---

    private val challengingItemSchema = Schema.obj(
        properties = mapOf(
            "cardType" to Schema.enumeration(listOf("vocab", "phrase", "grammar"), "Item category"),
            "skillType" to Schema.enumeration(
                listOf("reading", "writing", "speaking", "listening", "grammar", "vocabulary"),
                "Primary skill reinforced"
            ),
            "term" to Schema.string("Word, phrase, or grammar pattern in target language"),
            "transliteration" to Schema.string("Latin transliteration for Russian, empty string for French"),
            "meaning" to Schema.string("Concise English meaning or rule summary"),
            "exampleSentence" to Schema.string("Short natural sentence in target language"),
            "grammarNote" to Schema.string("Brief usage, case/gender, or conjugation note")
        )
    )

    private val dailyLessonSchema = Schema.obj(
        properties = mapOf(
            "topicTitle" to Schema.string("Engaging fresh daily topic title in English"),
            "topicSummary" to Schema.string("One-sentence summary of what the learner will practice"),
            "focusSkills" to Schema.array(
                Schema.string(),
                "1 to 3 weakest skills prioritized in this lesson"
            ),
            "estimatedMinutes" to Schema.integer("Estimated session minutes"),
            "readingPassage" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string("Short title in target language"),
                    "text" to Schema.string("Authentic reading text tailored strictly to user reading CEFR level"),
                    "transliteration" to Schema.string("Latin transliteration for Russian; empty string for French"),
                    "translation" to Schema.string("Natural English translation"),
                    "question" to Schema.string("Comprehension question in English"),
                    "options" to Schema.array(Schema.string(), "Exactly 4 answer options in English"),
                    "correctIndex" to Schema.integer("0-based index of the correct option"),
                    "explanation" to Schema.string("Brief explanation citing the passage")
                )
            ),
            "listeningExercise" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string("Short listening scenario title"),
                    "script" to Schema.string("Natural spoken monologue or short dialogue tailored to listening CEFR level"),
                    "transliteration" to Schema.string("Latin transliteration for Russian; empty string for French"),
                    "translation" to Schema.string("English translation"),
                    "question" to Schema.string("Listening comprehension question in English"),
                    "options" to Schema.array(Schema.string(), "Exactly 4 answer options in English"),
                    "correctIndex" to Schema.integer("0-based index of correct option"),
                    "explanation" to Schema.string("Why the answer is correct")
                )
            ),
            "grammarFocus" to Schema.obj(
                properties = mapOf(
                    "conceptTitle" to Schema.string("Targeted grammar concept title"),
                    "explanation" to Schema.string("Clear, concise rule explanation adapted to grammar CEFR level"),
                    "exampleOriginal" to Schema.string("Example sentence in target language"),
                    "exampleTransliteration" to Schema.string("Transliteration for Russian; empty string for French"),
                    "exampleTranslation" to Schema.string("English translation"),
                    "prompt" to Schema.string("Fill-in-the-blank or choice grammar drill sentence"),
                    "options" to Schema.array(Schema.string(), "Exactly 4 options"),
                    "correctIndex" to Schema.integer("0-based index of correct option"),
                    "feedback" to Schema.string("Explanation of the correct form")
                )
            ),
            "writingPrompt" to Schema.obj(
                properties = mapOf(
                    "instruction" to Schema.string("Open-ended writing prompt tailored to writing CEFR level"),
                    "targetLevel" to Schema.string("CEFR code used for writing prompt"),
                    "hint" to Schema.string("Helpful structure or vocabulary hint"),
                    "sampleAnswer" to Schema.string("Model answer in target language")
                )
            ),
            "speakingPrompt" to Schema.obj(
                properties = mapOf(
                    "instruction" to Schema.string("Short spoken response instruction tailored to speaking CEFR level"),
                    "targetPhrase" to Schema.string("Natural phrase or 1-2 sentences to speak aloud"),
                    "transliteration" to Schema.string("Transliteration for Russian; empty string for French"),
                    "translation" to Schema.string("English translation"),
                    "phoneticTip" to Schema.string("Specific stress, vowel reduction, liaison, or nasal tip")
                )
            ),
            "challengingItems" to Schema.array(
                challengingItemSchema,
                "5 to 6 genuinely challenging words, phrases, or grammar rules from this lesson to extract for spaced repetition"
            )
        )
    )

    private val writingEvalSchema = Schema.obj(
        properties = mapOf(
            "score" to Schema.integer("Score from 0 to 100"),
            "correctedText" to Schema.string("Corrected and natural target-language version"),
            "feedback" to Schema.string("Concise, encouraging breakdown of grammar, gender/case, spelling, and tone"),
            "naturalTip" to Schema.string("One memorable tip to sound more native"),
            "newCards" to Schema.array(
                challengingItemSchema,
                "0 to 2 review cards capturing the learner's mistakes or useful upgrades"
            )
        )
    )

    private val speakingEvalSchema = Schema.obj(
        properties = mapOf(
            "score" to Schema.integer("Overall speaking score from 0 to 100"),
            "heardTranscript" to Schema.string("Exact transcription of what the learner actually spoke in the audio (or empty if unintelligible/silence)"),
            "pronunciationScore" to Schema.integer("Phonetics, stress, accent, and sound quality score 0 to 100"),
            "accuracyScore" to Schema.integer("Word/grammar accuracy vs target phrase score 0 to 100"),
            "fluencyScore" to Schema.integer("Pace, rhythm, liaison, and natural flow score 0 to 100"),
            "wordIssues" to Schema.array(
                Schema.string(),
                "0 to 4 concise notes on specific words/syllables mispronounced, missed, or nailed"
            ),
            "feedback" to Schema.string("Specific, honest evaluation grounded in what was actually heard"),
            "pronunciationTip" to Schema.string("Actionable tip targeting the biggest phonetic gap heard (e.g., Russian vowel reduction/stress/palatalization or French nasal vowels/liaison/silent letters)"),
            "encouragement" to Schema.string("Short genuine closing sentence")
        )
    )

    private val reviewQuizSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short engaging title for today's quick-fire review quiz"),
            "questions" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "cardId" to Schema.string("Exact cardId provided in input"),
                        "skillType" to Schema.enumeration(
                            listOf("reading", "writing", "speaking", "listening", "grammar", "vocabulary"),
                            "Skill reinforced"
                        ),
                        "questionMode" to Schema.enumeration(
                            listOf("choice", "listening", "grammar_fill"),
                            "Quiz interaction style"
                        ),
                        "prompt" to Schema.string("Clear quiz question prompt"),
                        "audioText" to Schema.string("Target-language text to speak via TTS (for listening mode or reinforcement)"),
                        "options" to Schema.array(Schema.string(), "Exactly 4 answer choices"),
                        "correctIndex" to Schema.integer("0-based index of the correct choice"),
                        "explanation" to Schema.string("Short explanation referencing the concept or word")
                    )
                ),
                "Quick-fire review questions, one per supplied card"
            )
        )
    )

    private val strategySchema = Schema.obj(
        properties = mapOf(
            "strategySummary" to Schema.string("2-sentence analysis of the learner's strengths, friction points, and optimal next strategy"),
            "promptDirectives" to Schema.string("Concrete, actionable instructions that will be injected verbatim into future Gemini lesson prompts (e.g., pacing, exercise emphasis, error drills, tone, sentence length)"),
            "encouragement" to Schema.string("Warm, personalized motivational message referencing real progress"),
            "recommendedFocusSkill" to Schema.enumeration(
                listOf("reading", "writing", "speaking", "listening", "grammar", "vocabulary"),
                "Highest-ROI skill to focus next"
            ),
            "recommendedReminderHour" to Schema.integer("Best hour of day 7..21 for a gentle study reminder"),
            "notificationTitle" to Schema.string("Short crisp notification title (max 50 chars)"),
            "notificationBody" to Schema.string("Motivational notification body tied to their streak and focus skill (max 120 chars)"),
            "suggestedContentTopic" to Schema.string("Specific real-world book, article, or cultural passage idea matched to their interests")
        )
    )

    private val contentBreakdownSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Passage or excerpt title"),
            "sourceStyle" to Schema.string("Style or inspiration (e.g. Literary Novel Excerpt, Café Essay, Culture Article)"),
            "estimatedCefr" to Schema.string("Estimated CEFR difficulty code like A2 or B1"),
            "culturalContext" to Schema.string("1-2 sentences explaining cultural tone, idioms, or literary context"),
            "sentences" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "original" to Schema.string("Single sentence in target language"),
                        "transliteration" to Schema.string("Transliteration for Russian; empty string for French"),
                        "translation" to Schema.string("Natural English translation"),
                        "note" to Schema.string("Key grammar structure, idiom, or nuance inside this sentence")
                    )
                ),
                "Sentence-by-sentence breakdown (4 to 6 sentences)"
            ),
            "keyItems" to Schema.array(
                challengingItemSchema,
                "4 to 5 high-value vocabulary or grammar items to add to spaced repetition"
            )
        )
    )

    // --- Lazy Model Pairs (Primary: gemini-4-hydrogen LOW -> Fallback: gemini-3.5-flash-lite MINIMAL) ---

    private fun jsonModel(modelName: String, level: ThinkingLevel, schema: Schema, maxTokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryLessonModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, dailyLessonSchema, 8192) }
    private val fallbackLessonModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, dailyLessonSchema, 8192) }

    private val primaryWritingModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, writingEvalSchema, 4096) }
    private val fallbackWritingModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, writingEvalSchema, 4096) }

    private val primarySpeakingModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, speakingEvalSchema, 4096) }
    private val fallbackSpeakingModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, speakingEvalSchema, 4096) }

    private val primaryQuizModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, reviewQuizSchema, 4096) }
    private val fallbackQuizModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, reviewQuizSchema, 4096) }

    private val primaryStrategyModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, strategySchema, 4096) }
    private val fallbackStrategyModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, strategySchema, 4096) }

    private val primaryBreakdownModel by lazy { jsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, contentBreakdownSchema, 6144) }
    private val fallbackBreakdownModel by lazy { jsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, contentBreakdownSchema, 6144) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStreamText(primary, prompt)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStreamText(fallback, prompt)
        }
    }

    private suspend fun collectStreamText(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private suspend fun streamContentWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        input: Content
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStreamContent(primary, input)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary multimodal model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary multimodal model transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStreamContent(fallback, input)
        }
    }

    private suspend fun collectStreamContent(model: GenerativeModel, input: Content): String {
        val buffer = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private fun coachDirectiveBlock(customPromptDirectives: String): String =
        if (customPromptDirectives.isNotBlank()) {
            "\nSELF-EVOLVED COACH DIRECTIVES (learned from this learner's past sessions — follow closely):\n$customPromptDirectives\n"
        } else {
            ""
        }

    // --- 1. Daily Adaptive Multi-Skill Lesson Generation ---

    suspend fun generateDailyLesson(
        language: StudyLanguage,
        dateKey: String,
        levels: Map<String, Int>,
        interests: List<String>,
        dailyGoalMinutes: Int,
        showStressMarks: Boolean,
        pastTopics: List<String>,
        dueReviewTerms: List<String>,
        customPromptDirectives: String = ""
    ): GeneratedLessonDraft {
        val levelLines = SkillType.entries.joinToString("\n") { skill ->
            val score = levels[skill.key] ?: 30
            val cefr = CefrLevel.fromScore(score)
            "- ${skill.label}: ${cefr.code} (${cefr.title}, score $score/600)"
        }
        val weakest = SkillLevelMaps.weakestSkills(levels, 2).joinToString(", ") { it.label }
        val avoidList = if (pastTopics.isEmpty()) "None yet" else pastTopics.take(12).joinToString("; ")
        val reviewTerms = if (dueReviewTerms.isEmpty()) "None" else dueReviewTerms.take(5).joinToString(", ")
        val evolvedSection = if (customPromptDirectives.isNotBlank()) {
            "\nSELF-EVOLVED ADAPTIVE DIRECTIVES (learned from this learner's past sessions — follow closely):\n$customPromptDirectives\n"
        } else {
            ""
        }
        val stressInstruction = if (language == StudyLanguage.RUSSIAN && showStressMarks) {
            "Include combining acute stress marks (e.g., молокó) on multi-syllable Russian words in reading text, grammar examples, and speaking target phrase."
        } else if (language == StudyLanguage.RUSSIAN) {
            "Use clean standard Russian Cyrillic without stress marks."
        } else {
            "Use natural idiomatic French with accurate diacritics (é, è, ê, ç, œ, à, ù)."
        }
        val translitInstruction = if (language == StudyLanguage.RUSSIAN) {
            "Provide accurate, readable Latin transliteration in every transliteration field."
        } else {
            "Leave all transliteration fields as empty strings \"\"."
        }

        val prompt = """
            You are an expert ${language.displayName} tutor crafting ONE fresh, culturally rich, personalized daily lesson for $dateKey.
            Target session duration: $dailyGoalMinutes minutes.
            Learner interests: ${interests.ifEmpty { listOf("Daily Life", "Travel", "Culture") }.joinToString(", ")}.

            The learner has DIFFERENT proficiency levels across skills. Adapt EACH section strictly to its OWN skill level:
            $levelLines
            Prioritize reinforcing the weakest skills: $weakest.
            $evolvedSection
            Topics already covered (DO NOT repeat these; pick a fresh real-world angle): $avoidList
            Spaced-repetition terms due for review (naturally weave 1-2 in if fitting): $reviewTerms

            Language rules:
            - $stressInstruction
            - $translitInstruction
            - Keep reading passage concise (3-5 sentences for A1-A2, 5-7 sentences for B1+).
            - Keep listening script natural and speakable aloud by TTS (2-4 short lines).
            - Ensure every multiple-choice question has EXACTLY 4 distinct options and a valid 0..3 correctIndex.
            - Extract 5 to 6 genuinely challenging words, phrases, or grammar rules from THIS lesson into challengingItems so they enter the user's spaced repetition deck. Include at least 1 grammar item.
            - Keep all explanations crystal clear, concise, and encouraging.
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryLessonModel, fallbackLessonModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty lesson response.")

        val root = JSONObject(rawJson)
        val readingObj = root.getJSONObject("readingPassage")
        val listeningObj = root.getJSONObject("listeningExercise")
        val grammarObj = root.getJSONObject("grammarFocus")
        val writingObj = root.getJSONObject("writingPrompt")
        val speakingObj = root.getJSONObject("speakingPrompt")

        return GeneratedLessonDraft(
            language = language,
            dateKey = dateKey,
            topicTitle = root.getString("topicTitle").trim(),
            topicSummary = root.getString("topicSummary").trim(),
            targetCefrSummary = SkillLevelMaps.cefrSummary(levels),
            focusSkills = parseStringList(root.optJSONArray("focusSkills")).take(4),
            estimatedMinutes = root.optInt("estimatedMinutes", dailyGoalMinutes).coerceIn(5, 60),
            readingPassage = ReadingPassage(
                title = readingObj.optString("title"),
                text = readingObj.optString("text"),
                transliteration = readingObj.optString("transliteration"),
                translation = readingObj.optString("translation"),
                question = readingObj.optString("question"),
                options = parseStringList(readingObj.optJSONArray("options")).take(4),
                correctIndex = readingObj.optInt("correctIndex", 0).coerceIn(0, 3),
                explanation = readingObj.optString("explanation")
            ),
            listeningExercise = ListeningExercise(
                title = listeningObj.optString("title"),
                script = listeningObj.optString("script"),
                transliteration = listeningObj.optString("transliteration"),
                translation = listeningObj.optString("translation"),
                question = listeningObj.optString("question"),
                options = parseStringList(listeningObj.optJSONArray("options")).take(4),
                correctIndex = listeningObj.optInt("correctIndex", 0).coerceIn(0, 3),
                explanation = listeningObj.optString("explanation")
            ),
            grammarFocus = GrammarFocus(
                conceptTitle = grammarObj.optString("conceptTitle"),
                explanation = grammarObj.optString("explanation"),
                exampleOriginal = grammarObj.optString("exampleOriginal"),
                exampleTransliteration = grammarObj.optString("exampleTransliteration"),
                exampleTranslation = grammarObj.optString("exampleTranslation"),
                prompt = grammarObj.optString("prompt"),
                options = parseStringList(grammarObj.optJSONArray("options")).take(4),
                correctIndex = grammarObj.optInt("correctIndex", 0).coerceIn(0, 3),
                feedback = grammarObj.optString("feedback")
            ),
            writingPrompt = WritingPrompt(
                instruction = writingObj.optString("instruction"),
                targetLevel = writingObj.optString("targetLevel", CefrLevel.fromScore(levels[SkillType.WRITING.key] ?: 30).code),
                hint = writingObj.optString("hint"),
                sampleAnswer = writingObj.optString("sampleAnswer")
            ),
            speakingPrompt = SpeakingPrompt(
                instruction = speakingObj.optString("instruction"),
                targetPhrase = speakingObj.optString("targetPhrase"),
                transliteration = speakingObj.optString("transliteration"),
                translation = speakingObj.optString("translation"),
                phoneticTip = speakingObj.optString("phoneticTip")
            ),
            challengingItems = parseChallengingItems(root.optJSONArray("challengingItems"))
        )
    }

    // --- 2. Writing Evaluation & Mistake Extraction ---

    suspend fun evaluateWriting(
        language: StudyLanguage,
        writingLevel: CefrLevel,
        promptInstruction: String,
        sampleAnswer: String,
        learnerSubmission: String,
        customPromptDirectives: String = ""
    ): WritingEvaluation {
        val prompt = """
            You are a warm, precise ${language.displayName} writing coach.
            Learner Writing CEFR Level: ${writingLevel.code} (${writingLevel.title}).
            Prompt given to learner: $promptInstruction
            Reference example: $sampleAnswer
            Learner's submission: $learnerSubmission
            ${coachDirectiveBlock(customPromptDirectives)}
            Evaluate accurately for their level:
            - Score 0-100 fairly (reward clear communication at A1/A2 while gently fixing errors).
            - Provide correctedText in natural ${language.displayName}.
            - Give clear, concise feedback on grammar, spelling, word order, and register.
            - Provide 1 memorable naturalTip.
            - Extract 0 to 2 newCards for mistakes or valuable upgrades worth reviewing with spaced repetition. For French leave transliteration as "".
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryWritingModel, fallbackWritingModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty evaluation.")

        val obj = JSONObject(rawJson)
        return WritingEvaluation(
            score = obj.optInt("score", 70).coerceIn(0, 100),
            correctedText = obj.optString("correctedText"),
            feedback = obj.optString("feedback"),
            naturalTip = obj.optString("naturalTip"),
            newCards = parseChallengingItems(obj.optJSONArray("newCards")).take(2)
        )
    }

    // --- 3. Multimodal Speaking Evaluation (Real Audio -> Gemini) ---

    suspend fun evaluateSpeakingAudio(
        language: StudyLanguage,
        speakingLevel: CefrLevel,
        targetPhrase: String,
        wavAudioBytes: ByteArray,
        customPromptDirectives: String = ""
    ): SpeakingEvaluation {
        val languagePhonetics = if (language == StudyLanguage.RUSSIAN) {
            "word stress placement, vowel reduction (akanie/ikanie), hard vs soft consonants (palatalization), final consonant devoicing, and natural sentence intonation"
        } else {
            "nasal vowels (an/on/in/un), silent final consonants, liaisons/enchaînement, uvular 'r', rounded vowels (u vs ou), and even syllable rhythm"
        }

        val promptText = """
            You are a strict, perceptive native ${language.displayName} pronunciation coach listening DIRECTLY to the learner's voice recording.
            Learner Speaking CEFR Level: ${speakingLevel.code} (${speakingLevel.title}).
            Target phrase they were trying to say: "$targetPhrase"
            ${coachDirectiveBlock(customPromptDirectives)}
            IMPORTANT GRADING RULES:
            - Judge what you ACTUALLY HEAR in the attached audio — do NOT assume they said the target phrase correctly.
            - If the recording is silent, mostly noise, wrong language, or cut off, score it low (0-25), set heardTranscript accordingly, and clearly explain what happened.
            - Listen closely for $languagePhonetics.
            - Transcribe faithfully in heardTranscript using ${language.displayName} script (never auto-fix mistakes in the transcript).
            - Score strictly and honestly:
              - pronunciationScore (0-100): phonetic clarity, stress, accent, sound accuracy.
              - accuracyScore (0-100): words/endings matched vs target phrase.
              - fluencyScore (0-100): natural pace, rhythm, minimal awkward hesitation.
              - score (0-100): overall weighted score (pronunciation 50%, accuracy 30%, fluency 20%).
            - In wordIssues, list 0-4 short concrete items naming the exact word or syllable (e.g. "word → issue or nailed it").
            - Give 1 concrete pronunciationTip targeting the SINGLE highest-impact sound issue you heard.
            - Keep feedback crisp, fair, and encouraging without inflating scores.
        """.trimIndent()

        val input = content {
            inlineData(wavAudioBytes, "audio/wav")
            text(promptText)
        }

        val rawJson = streamContentWithFallback(primarySpeakingModel, fallbackSpeakingModel, input)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty speaking evaluation.")

        return parseSpeakingEvaluation(JSONObject(rawJson), gradedFromAudio = true)
    }

    // Text fallback only when microphone is unavailable
    suspend fun evaluateSpeaking(
        language: StudyLanguage,
        speakingLevel: CefrLevel,
        targetPhrase: String,
        spokenTranscript: String,
        customPromptDirectives: String = ""
    ): SpeakingEvaluation {
        val prompt = """
            You are a ${language.displayName} speaking coach. Note: NO audio was attached — you only have the learner's typed phrase.
            Learner Speaking CEFR Level: ${speakingLevel.code} (${speakingLevel.title}).
            Target phrase: "$targetPhrase"
            Typed phrase: "$spokenTranscript"
            ${coachDirectiveBlock(customPromptDirectives)}
            Be transparent in feedback that pronunciation audio wasn't heard, so scores reflect text accuracy only:
            - Set heardTranscript to the exact typed phrase.
            - Score accuracyScore honestly comparing words/forms/diacritics.
            - Set pronunciationScore equal to accuracyScore and fluencyScore equal to accuracyScore.
            - List any missed/wrong words in wordIssues.
            - Give 1 helpful pronunciationTip for practicing this phrase aloud.
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primarySpeakingModel, fallbackSpeakingModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty speaking evaluation.")

        return parseSpeakingEvaluation(JSONObject(rawJson), gradedFromAudio = false)
    }

    private fun parseSpeakingEvaluation(obj: JSONObject, gradedFromAudio: Boolean): SpeakingEvaluation {
        val overall = obj.optInt("score", 65).coerceIn(0, 100)
        return SpeakingEvaluation(
            score = overall,
            feedback = obj.optString("feedback"),
            pronunciationTip = obj.optString("pronunciationTip"),
            encouragement = obj.optString("encouragement"),
            heardTranscript = obj.optString("heardTranscript"),
            pronunciationScore = obj.optInt("pronunciationScore", overall).coerceIn(0, 100),
            accuracyScore = obj.optInt("accuracyScore", overall).coerceIn(0, 100),
            fluencyScore = obj.optInt("fluencyScore", overall).coerceIn(0, 100),
            wordIssues = parseStringList(obj.optJSONArray("wordIssues")).take(4),
            gradedFromAudio = gradedFromAudio
        )
    }

    // --- 4. Daily Quick-Fire Spaced Repetition Quiz Generation ---

    suspend fun generateQuickFireQuiz(
        language: StudyLanguage,
        levels: Map<String, Int>,
        dueCards: List<ReviewCard>,
        customPromptDirectives: String = ""
    ): ReviewQuiz {
        val selected = dueCards.take(6)
        val cardsBlock = selected.joinToString("\n") { card ->
            """
            - cardId: ${card.id}
              type: ${card.cardType}
              skill: ${card.skillType}
              term: ${card.term}
              meaning: ${card.meaning}
              example: ${card.exampleSentence}
              note: ${card.grammarNote}
              lapses: ${card.lapses}
            """.trimIndent()
        }
        val levelSummary = SkillLevelMaps.cefrSummary(levels)

        val prompt = """
            Build a fast, varied daily spaced-repetition quick-fire quiz in ${language.displayName} from these review cards extracted from the learner's past lessons.
            Learner independent skill levels: $levelSummary.
            ${coachDirectiveBlock(customPromptDirectives)}
            Cards to test (create EXACTLY 1 question per card using its exact cardId):
            $cardsBlock

            Mix questionMode across:
            - "choice" (recall meaning, usage, or best translation)
            - "listening" (audioText will be played aloud via TTS before the user answers! Write a natural question asking what the spoken word/sentence means or implies)
            - "grammar_fill" (short target-language sentence with a blank ___ and 4 forms/words to pick from)

            Rules:
            - Tailor distractors to the learner's level so questions feel crisp and fair.
            - Always populate audioText with a clean speakable ${language.displayName} phrase (no blanks).
            - Always provide EXACTLY 4 distinct options and a valid 0..3 correctIndex.
            - Keep explanations short and memorable (1-2 sentences).
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryQuizModel, fallbackQuizModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty review quiz.")

        val root = JSONObject(rawJson)
        val cardById = selected.associateBy { it.id }
        val qArr = root.optJSONArray("questions") ?: JSONArray()
        val questions = buildList {
            for (i in 0 until qArr.length()) {
                val obj = qArr.optJSONObject(i) ?: continue
                val cardId = obj.optString("cardId")
                val card = cardById[cardId] ?: selected.getOrNull(i) ?: continue
                val options = parseStringList(obj.optJSONArray("options")).take(4)
                if (options.size < 2) continue
                add(
                    ReviewQuizQuestion(
                        cardId = card.id,
                        skillType = obj.optString("skillType", card.skillType),
                        questionMode = obj.optString("questionMode", "choice"),
                        prompt = obj.optString("prompt"),
                        audioText = obj.optString("audioText").ifBlank { card.term },
                        options = options,
                        correctIndex = obj.optInt("correctIndex", 0).coerceIn(0, options.lastIndex),
                        explanation = obj.optString("explanation"),
                        targetTerm = card.term,
                        transliteration = card.transliteration,
                        meaning = card.meaning
                    )
                )
            }
        }
        return ReviewQuiz(
            language = language,
            title = root.optString("title", "Quick-Fire Review"),
            questions = questions
        )
    }

    // --- 5. Self-Evolving AI Strategy & Dynamic Prompt Mutation ---

    suspend fun evolveLearningStrategy(
        streakCount: Long,
        totalLessons: Long,
        russianLevels: Map<String, Int>,
        frenchLevels: Map<String, Int>,
        interests: List<String>,
        recentLessonSummaries: List<String>,
        highLapseTerms: List<String>,
        avgQuizAccuracy: Int,
        previousDirectives: String
    ): AiStrategyEvolution {
        val ruLine = SkillType.entries.joinToString(", ") { "${it.shortLabel}:${CefrLevel.fromScore(russianLevels[it.key] ?: 30).code}(${russianLevels[it.key] ?: 30})" }
        val frLine = SkillType.entries.joinToString(", ") { "${it.shortLabel}:${CefrLevel.fromScore(frenchLevels[it.key] ?: 30).code}(${frenchLevels[it.key] ?: 30})" }

        val prompt = """
            You are the self-evolving meta-coach inside a Russian & French language learning app.
            Analyze this learner's real telemetry and rewrite your own promptDirectives so future Gemini lessons become smarter and more effective for them!

            Learner telemetry:
            - Current streak: $streakCount days
            - Completed lessons total: $totalLessons
            - Russian independent skills: $ruLine
            - French independent skills: $frLine
            - Interests: ${interests.joinToString(", ").ifBlank { "Travel, Culture" }}
            - Average SRS quick-fire quiz accuracy: $avgQuizAccuracy%
            - Recent completed lesson topics & scores: ${recentLessonSummaries.ifEmpty { listOf("Just starting out") }.joinToString(" | ")}
            - Most-missed / high-lapse SRS items: ${highLapseTerms.ifEmpty { listOf("None yet") }.joinToString(", ")}
            - Previous promptDirectives: ${previousDirectives.ifBlank { "None yet (version 0)" }}

            Produce an evolved coaching strategy:
            1. strategySummary: Crisp 2-sentence insight on what's working and what to sharpen next.
            2. promptDirectives: 3-4 concrete, imperative instructions that WILL BE injected verbatim into future daily lesson prompts to adapt pedagogy, difficulty, sentence rhythm, and error remediation.
            3. encouragement: Warm, motivating, non-cliché note celebrating their momentum.
            4. recommendedFocusSkill: The single skill needing the highest-leverage boost right now.
            5. recommendedReminderHour: Best local hour (7..21) for a daily habit nudge.
            6. notificationTitle & notificationBody: Crisp motivational push notification copy referencing their streak or interest.
            7. suggestedContentTopic: One specific real-world book passage, short story motif, or cultural article idea tailored to their interests.
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryStrategyModel, fallbackStrategyModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty strategy evolution.")

        val obj = JSONObject(rawJson)
        return AiStrategyEvolution(
            strategySummary = obj.optString("strategySummary"),
            promptDirectives = obj.optString("promptDirectives"),
            encouragement = obj.optString("encouragement"),
            recommendedFocusSkill = obj.optString("recommendedFocusSkill", "listening"),
            recommendedReminderHour = obj.optInt("recommendedReminderHour", 19).coerceIn(7, 21),
            notificationTitle = obj.optString("notificationTitle", "Time for Russian & French"),
            notificationBody = obj.optString("notificationBody", "A quick adaptive session keeps your streak glowing."),
            suggestedContentTopic = obj.optString("suggestedContentTopic")
        )
    }

    // --- 6. Real-World Passage & Book Breakdown Lab ---

    suspend fun breakdownRealContent(
        language: StudyLanguage,
        readingLevel: CefrLevel,
        interests: List<String>,
        pastedText: String,
        topicIdea: String,
        showStressMarks: Boolean,
        customPromptDirectives: String = ""
    ): RealContentBreakdown {
        val taskSection = if (pastedText.isNotBlank()) {
            """
            Analyze this EXACT real-world ${language.displayName} passage provided by the learner:
            \"\"\"
            ${pastedText.take(1600)}
            \"\"\"
            """.trimIndent()
        } else {
            val theme = topicIdea.ifBlank { interests.firstOrNull() ?: "Café & Literature" }
            """
            Write a short, rich, authentic-feeling ${language.displayName} literary excerpt or magazine-style passage (4-5 sentences) inspired by "$theme" matched to CEFR ${readingLevel.code} (${readingLevel.title}), then break it down thoroughly.
            ${if (language == StudyLanguage.RUSSIAN && showStressMarks) "Add acute stress marks on multi-syllable Russian words." else ""}
            """.trimIndent()
        }
        val translitRule = if (language == StudyLanguage.RUSSIAN) "Include Latin transliteration for every sentence and card." else "Leave transliteration as empty strings \"\"."

        val prompt = """
            You are a bilingual literary tutor breaking down real ${language.displayName} content for a learner at Reading CEFR ${readingLevel.code}.
            $taskSection
            $translitRule
            ${coachDirectiveBlock(customPromptDirectives)}
            Break the passage into 4-6 clear sentence objects with original, transliteration, natural English translation, and a concise grammar/idiom/style note.
            Extract 4-5 high-value challenging words, idioms, or grammar patterns into keyItems for spaced repetition.
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryBreakdownModel, fallbackBreakdownModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("Gemini returned an empty passage breakdown.")

        val root = JSONObject(rawJson)
        val sentArr = root.optJSONArray("sentences") ?: JSONArray()
        val sentences = buildList {
            for (i in 0 until sentArr.length()) {
                val obj = sentArr.optJSONObject(i) ?: continue
                add(
                    SentenceBreakdown(
                        original = obj.optString("original"),
                        transliteration = obj.optString("transliteration"),
                        translation = obj.optString("translation"),
                        note = obj.optString("note")
                    )
                )
            }
        }

        return RealContentBreakdown(
            language = language,
            title = root.optString("title", "Passage Breakdown"),
            sourceStyle = root.optString("sourceStyle", "Authentic Passage"),
            estimatedCefr = root.optString("estimatedCefr", readingLevel.code),
            culturalContext = root.optString("culturalContext"),
            sentences = sentences,
            keyItems = parseChallengingItems(root.optJSONArray("keyItems"))
        )
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optString(i)
                if (item.isNotBlank()) add(item)
            }
        }
    }

    private fun parseChallengingItems(array: JSONArray?): List<ChallengingItem> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val term = obj.optString("term").trim()
                val meaning = obj.optString("meaning").trim()
                if (term.isNotEmpty() && meaning.isNotEmpty()) {
                    add(
                        ChallengingItem(
                            cardType = obj.optString("cardType", "vocab"),
                            skillType = obj.optString("skillType", "vocabulary"),
                            term = term,
                            transliteration = obj.optString("transliteration").trim(),
                            meaning = meaning,
                            exampleSentence = obj.optString("exampleSentence").trim(),
                            grammarNote = obj.optString("grammarNote").trim()
                        )
                    )
                }
            }
        }
    }
}
