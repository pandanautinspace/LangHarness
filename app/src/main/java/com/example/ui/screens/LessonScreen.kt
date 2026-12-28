package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.audio.rememberLanguageAudioController
import com.example.data.model.AsyncActionState
import com.example.data.model.DailyLesson
import com.example.data.model.SpeakingEvaluation
import com.example.data.model.StudyLanguage
import com.example.data.model.UserProfile
import com.example.data.model.WritingEvaluation
import com.example.ui.components.SectionStatusDot
import com.example.ui.components.languageAccent
import com.example.ui.theme.SageGreen

private val LESSON_TABS = listOf("Read", "Listen", "Grammar", "Write", "Speak")
private val LESSON_KEYS = listOf("reading", "listening", "grammar", "writing", "speaking")

@Composable
fun LessonScreen(
    profile: UserProfile,
    lesson: DailyLesson,
    writingEvalState: AsyncActionState<WritingEvaluation>,
    speakingEvalState: AsyncActionState<SpeakingEvaluation>,
    onBack: () -> Unit,
    onMarkSection: (String) -> Unit,
    onEvaluateWriting: (String) -> Unit,
    onEvaluateSpeaking: (String) -> Unit,
    onEvaluateSpeakingAudio: (ByteArray) -> Unit,
    onCompleteLesson: (readingOk: Boolean, listeningOk: Boolean, grammarOk: Boolean) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val audio = rememberLanguageAudioController()
    val language = lesson.studyLanguage()
    val accent = languageAccent(language)

    var selectedTab by remember { mutableIntStateOf(0) }
    var showTransliteration by remember(profile.showTransliteration) { mutableStateOf(profile.showTransliteration) }

    var readingAnswer by remember(lesson.id) { mutableIntStateOf(-1) }
    var listeningAnswer by remember(lesson.id) { mutableIntStateOf(-1) }
    var grammarAnswer by remember(lesson.id) { mutableIntStateOf(-1) }

    var showReadingTranslation by remember(lesson.id) { mutableStateOf(false) }
    var showListeningTranscript by remember(lesson.id) { mutableStateOf(false) }

    var writingDraft by remember(lesson.id) { mutableStateOf(lesson.userWritingSubmission) }
    var speakingTranscript by remember(lesson.id) { mutableStateOf(lesson.userSpeakingTranscript) }
    var showTextFallback by remember(lesson.id) { mutableStateOf(false) }
    var micPermissionError by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            audio.startRecording(
                onError = { msg -> micPermissionError = msg }
            )
        } else {
            micPermissionError = "Microphone permission declined. You can type what you said below instead."
            showTextFallback = true
        }
    }

    val reading = lesson.reading()
    val listening = lesson.listening()
    val grammar = lesson.grammar()
    val writing = lesson.writing()
    val speaking = lesson.speaking()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top App Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("lesson_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Today")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = lesson.topicTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        Text(
                            text = "${language.displayName} • ${lesson.targetCefrSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (language == StudyLanguage.RUSSIAN) {
                        IconButton(
                            onClick = { showTransliteration = !showTransliteration },
                            modifier = Modifier.testTag("toggle_transliteration_button")
                        ) {
                            Icon(
                                imageVector = if (showTransliteration) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = "Toggle transliteration",
                                tint = accent
                            )
                        }
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = accent
                ) {
                    LESSON_TABS.forEachIndexed { idx, title ->
                        val isDone = LESSON_KEYS[idx] in lesson.completedSections
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            modifier = Modifier.testTag("lesson_tab_${LESSON_KEYS[idx]}"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SectionStatusDot(completed = isDone, accent = SageGreen)
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

        // Scrollable Section Body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        // READING
                        EditorialCard(title = reading.title, badge = "READING", accent = accent) {
                            Text(
                                text = reading.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (showTransliteration && reading.transliteration.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = reading.transliteration,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { audio.speak(reading.text, language.localeTag, slow = false) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Listen")
                                }
                                OutlinedButton(
                                    onClick = { showReadingTranslation = !showReadingTranslation },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (showReadingTranslation) "Hide English" else "Translation")
                                }
                            }
                            if (showReadingTranslation && reading.translation.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = reading.translation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        QuizQuestionBlock(
                            question = reading.question,
                            options = reading.options,
                            correctIndex = reading.correctIndex,
                            selectedIndex = readingAnswer,
                            explanation = reading.explanation,
                            accent = accent,
                            onSelect = {
                                readingAnswer = it
                                onMarkSection("reading")
                            }
                        )
                    }

                    1 -> {
                        // LISTENING
                        EditorialCard(title = listening.title, badge = "LISTENING", accent = accent) {
                            Text(
                                text = "Listen carefully before revealing the transcript.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { audio.speak(listening.script, language.localeTag, slow = false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("listening_play_normal")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Play audio")
                                }
                                OutlinedButton(
                                    onClick = { audio.speak(listening.script, language.localeTag, slow = true) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("listening_play_slow")
                                ) {
                                    Icon(Icons.Filled.SlowMotionVideo, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Slow")
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { showListeningTranscript = !showListeningTranscript },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (showListeningTranscript) "Hide transcript" else "Reveal transcript")
                            }
                            if (showListeningTranscript) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(listening.script, style = MaterialTheme.typography.bodyLarge)
                                        if (showTransliteration && listening.transliteration.isNotBlank()) {
                                            Text(listening.transliteration, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (listening.translation.isNotBlank()) {
                                            Text(listening.translation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        QuizQuestionBlock(
                            question = listening.question,
                            options = listening.options,
                            correctIndex = listening.correctIndex,
                            selectedIndex = listeningAnswer,
                            explanation = listening.explanation,
                            accent = accent,
                            onSelect = {
                                listeningAnswer = it
                                onMarkSection("listening")
                            }
                        )
                    }

                    2 -> {
                        // GRAMMAR
                        EditorialCard(title = grammar.conceptTitle, badge = "GRAMMAR", accent = accent) {
                            Text(
                                text = grammar.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = accent.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(grammar.exampleOriginal, style = MaterialTheme.typography.titleMedium, color = accent)
                                    if (showTransliteration && grammar.exampleTransliteration.isNotBlank()) {
                                        Text(grammar.exampleTransliteration, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(grammar.exampleTranslation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        QuizQuestionBlock(
                            question = grammar.prompt,
                            options = grammar.options,
                            correctIndex = grammar.correctIndex,
                            selectedIndex = grammarAnswer,
                            explanation = grammar.feedback,
                            accent = accent,
                            onSelect = {
                                grammarAnswer = it
                                onMarkSection("grammar")
                            }
                        )
                    }

                    3 -> {
                        // WRITING
                        EditorialCard(title = "Write in ${language.displayName}", badge = "WRITING • ${writing.targetLevel}", accent = accent) {
                            Text(writing.instruction, style = MaterialTheme.typography.bodyLarge)
                            if (writing.hint.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Hint: ${writing.hint}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = writingDraft,
                                onValueChange = { writingDraft = it },
                                label = { Text("Your ${language.displayName} response") },
                                minLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("writing_input_field"),
                                shape = RoundedCornerShape(14.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val loading = writingEvalState is AsyncActionState.Loading
                            Button(
                                onClick = { onEvaluateWriting(writingDraft) },
                                enabled = !loading && writingDraft.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("evaluate_writing_button")
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Reviewing with Gemini...")
                                } else {
                                    Text("Check writing with Gemini")
                                }
                            }
                        }

                        when (writingEvalState) {
                            is AsyncActionState.Success -> {
                                val eval = writingEvalState.data
                                FeedbackCard(
                                    score = eval.score,
                                    primaryHeading = "Corrected version",
                                    primaryText = eval.correctedText,
                                    feedback = eval.feedback,
                                    tip = eval.naturalTip,
                                    savedCardsCount = eval.newCards.size
                                )
                            }
                            is AsyncActionState.Error -> {
                                ErrorBanner(writingEvalState.message)
                            }
                            else -> if (lesson.userWritingFeedback.isNotBlank()) {
                                FeedbackCard(
                                    score = (lesson.writingScore ?: 0L).toInt(),
                                    primaryHeading = "Saved feedback",
                                    primaryText = lesson.userWritingSubmission,
                                    feedback = lesson.userWritingFeedback,
                                    tip = "",
                                    savedCardsCount = 0
                                )
                            }
                        }
                    }

                    4 -> {
                        // SPEAKING (Direct Audio -> Gemini Multimodal Pronunciation Coaching)
                        EditorialCard(title = "Speak aloud", badge = "SPEAKING • REAL AUDIO", accent = accent) {
                            Text(
                                text = "${speaking.instruction} Gemini listens directly to your recording to judge stress, sounds, accuracy, and rhythm.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = accent.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(speaking.targetPhrase, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                                    if (showTransliteration && speaking.transliteration.isNotBlank()) {
                                        Text(speaking.transliteration, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(speaking.translation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (speaking.phoneticTip.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Pronunciation focus: ${speaking.phoneticTip}", style = MaterialTheme.typography.bodySmall, color = accent)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { audio.speak(speaking.targetPhrase, language.localeTag, slow = true) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(50.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Model slow")
                                }

                                Button(
                                    onClick = {
                                        if (audio.isRecording) {
                                            audio.stopRecording()
                                        } else {
                                            val hasPerm = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPerm) {
                                                micPermissionError = null
                                                audio.startRecording(
                                                    onError = { msg -> micPermissionError = msg }
                                                )
                                            } else {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (audio.isRecording) MaterialTheme.colorScheme.error else accent
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("speak_mic_button")
                                ) {
                                    Icon(
                                        imageVector = if (audio.isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (audio.isRecording) "Stop (${audio.recordingSeconds}s)" else if (audio.hasRecording) "Re-record" else "Record voice")
                                }
                            }

                            if (audio.isRecording) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Listening... speak clearly at natural pace (max 20s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    LinearProgressIndicator(
                                        progress = { audio.recordingLevel.coerceIn(0.04f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = MaterialTheme.colorScheme.error,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }

                            if (audio.hasRecording && !audio.isRecording) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (audio.isPlayingRecording) audio.stopPlayingRecording()
                                                else audio.playRecording()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (audio.isPlayingRecording) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                                contentDescription = "Play my recording",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (audio.isPlayingRecording) "Stop" else "Play mine")
                                        }
                                        Text(
                                            text = "${audio.recordingSeconds.coerceAtLeast(1)}s clip ready",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { audio.clearRecording() }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear recording")
                                        }
                                    }
                                }
                            }

                            val displayError = micPermissionError ?: audio.speechError
                            if (displayError != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(displayError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            val loading = speakingEvalState is AsyncActionState.Loading
                            Button(
                                onClick = {
                                    val wav = audio.getRecordedWavBytes()
                                    if (wav != null && wav.isNotEmpty()) {
                                        onEvaluateSpeakingAudio(wav)
                                    } else {
                                        onEvaluateSpeaking(speakingTranscript)
                                    }
                                },
                                enabled = !loading && !audio.isRecording && (audio.hasRecording || speakingTranscript.isNotBlank()),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("evaluate_speaking_button")
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Listening & analyzing...")
                                } else {
                                    Text(if (audio.hasRecording) "Judge my pronunciation with Gemini" else "Check typed phrase")
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (showTextFallback) "Hide typed fallback" else "No mic? Type what you said instead",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { showTextFallback = !showTextFallback }
                                    .padding(vertical = 8.dp)
                            )
                            if (showTextFallback) {
                                OutlinedTextField(
                                    value = speakingTranscript,
                                    onValueChange = { speakingTranscript = it },
                                    label = { Text("Typed phrase (text-only check)") },
                                    modifier = Modifier.fillMaxWidth().testTag("speaking_transcript_field"),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                        }

                        when (speakingEvalState) {
                            is AsyncActionState.Success -> {
                                SpeakingFeedbackCard(
                                    eval = speakingEvalState.data,
                                    targetPhrase = speaking.targetPhrase
                                )
                            }
                            is AsyncActionState.Error -> {
                                ErrorBanner(speakingEvalState.message)
                            }
                            else -> if (lesson.userSpeakingFeedback.isNotBlank()) {
                                FeedbackCard(
                                    score = (lesson.speakingScore ?: 0L).toInt(),
                                    primaryHeading = "Saved speaking feedback",
                                    primaryText = lesson.userSpeakingTranscript,
                                    feedback = lesson.userSpeakingFeedback,
                                    tip = "",
                                    savedCardsCount = 0
                                )
                            }
                        }
                    }
                }

                // Bottom lesson extracted items preview on the final step
                if (selectedTab == 4 && lesson.extractedItems().isNotEmpty()) {
                    EditorialCard(
                        title = "Added to Spaced Repetition (${lesson.extractedItems().size})",
                        badge = "REVIEW DECK",
                        accent = SageGreen
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            lesson.extractedItems().forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.term, style = MaterialTheme.typography.titleSmall)
                                            Text(item.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            text = item.cardType.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SageGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // Bottom Navigation Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedTab > 0) {
                    OutlinedButton(
                        onClick = { selectedTab -= 1 },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Previous")
                    }
                }
                if (selectedTab < LESSON_TABS.lastIndex) {
                    Button(
                        onClick = {
                            onMarkSection(LESSON_KEYS[selectedTab])
                            selectedTab += 1
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("lesson_next_step_button")
                    ) {
                        Text("Next: ${LESSON_TABS[selectedTab + 1]}")
                    }
                } else {
                    Button(
                        onClick = {
                            onCompleteLesson(
                                readingAnswer == reading.correctIndex,
                                listeningAnswer == listening.correctIndex,
                                grammarAnswer == grammar.correctIndex
                            )
                            onBack()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SageGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("complete_lesson_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (lesson.status == "completed") "Back to Today" else "Complete Lesson")
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialCard(
    title: String,
    badge: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun QuizQuestionBlock(
    question: String,
    options: List<String>,
    correctIndex: Int,
    selectedIndex: Int,
    explanation: String,
    accent: Color,
    onSelect: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(question, style = MaterialTheme.typography.titleSmall)
            options.forEachIndexed { idx, option ->
                val isSelected = selectedIndex == idx
                val isAnswered = selectedIndex >= 0
                val isCorrect = idx == correctIndex

                val bg = when {
                    isAnswered && isCorrect -> SageGreen.copy(alpha = 0.14f)
                    isAnswered && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                    isSelected -> accent.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                }
                val border = when {
                    isAnswered && isCorrect -> SageGreen
                    isAnswered && isSelected && !isCorrect -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(idx) },
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    border = BorderStroke(1.dp, border)
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                    )
                }
            }
            if (selectedIndex >= 0 && explanation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedIndex == correctIndex) SageGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = explanation,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackCard(
    score: Int,
    primaryHeading: String,
    primaryText: String,
    feedback: String,
    tip: String,
    savedCardsCount: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SageGreen.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, SageGreen.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(primaryHeading, style = MaterialTheme.typography.titleSmall, color = SageGreen)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SageGreen)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("$score%", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            if (primaryText.isNotBlank()) {
                Text(primaryText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(feedback, style = MaterialTheme.typography.bodyMedium)
            if (tip.isNotBlank()) {
                Text("Tip: $tip", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (savedCardsCount > 0) {
                Text(
                    "$savedCardsCount new card(s) added to your Spaced Repetition deck.",
                    style = MaterialTheme.typography.labelMedium,
                    color = SageGreen
                )
            }
        }
    }
}

@Composable
private fun SpeakingFeedbackCard(
    eval: SpeakingEvaluation,
    targetPhrase: String
) {
    val badgeColor = when {
        eval.score >= 80 -> SageGreen
        eval.score >= 55 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.error
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = badgeColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (eval.gradedFromAudio) "Audio pronunciation report" else "Text-only check",
                        style = MaterialTheme.typography.titleSmall,
                        color = badgeColor
                    )
                    Text(
                        text = if (eval.gradedFromAudio) "Graded directly from your voice" else "No audio attached",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeColor)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text("${eval.score}%", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (eval.gradedFromAudio) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniScorePill("Pronunciation", eval.pronunciationScore, Modifier.weight(1f))
                    MiniScorePill("Accuracy", eval.accuracyScore, Modifier.weight(1f))
                    MiniScorePill("Fluency", eval.fluencyScore, Modifier.weight(1f))
                }
            }

            if (eval.heardTranscript.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (eval.gradedFromAudio) "What Gemini actually heard:" else "Submitted text:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(eval.heardTranscript, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Target: $targetPhrase", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Text(eval.feedback, style = MaterialTheme.typography.bodyMedium)

            if (eval.wordIssues.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Word-by-word notes", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    eval.wordIssues.forEach { issue ->
                        Text("• $issue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (eval.pronunciationTip.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "Tip: ${eval.pronunciationTip}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (eval.encouragement.isNotBlank()) {
                Text(eval.encouragement, style = MaterialTheme.typography.bodySmall, color = badgeColor, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun MiniScorePill(label: String, score: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("$score%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(14.dp)
        )
    }
}
