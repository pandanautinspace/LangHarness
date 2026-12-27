package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.audio.rememberLanguageAudioController
import com.example.data.model.AsyncActionState
import com.example.data.model.ReviewCard
import com.example.data.model.ReviewQuiz
import com.example.data.model.ReviewRating
import com.example.data.model.Sm2Scheduler
import com.example.data.model.StudyLanguage
import com.example.data.model.UserProfile
import com.example.ui.components.LanguageSwitcherPill
import com.example.ui.components.languageAccent
import com.example.ui.theme.OchreGold
import com.example.ui.theme.SageGreen

@Composable
fun ReviewScreen(
    profile: UserProfile,
    reviewCards: List<ReviewCard>,
    quizGenState: AsyncActionState<ReviewQuiz>,
    onSwitchLanguage: (StudyLanguage) -> Unit,
    onGenerateQuiz: () -> Unit,
    onResetQuiz: () -> Unit,
    onRateCard: (ReviewCard, ReviewRating) -> Unit,
    onFinishQuiz: (total: Int, correct: Int, cardIds: List<String>, skills: List<String>) -> Unit,
    onDeleteCard: (String) -> Unit
) {
    val activeLang = profile.currentLanguage()
    val accent = languageAccent(activeLang)
    val audio = rememberLanguageAudioController()

    val langCards = reviewCards.filter { it.language == activeLang.code }
    val dueCards = langCards.filter { it.isDue() }

    // Active Quick-Fire Quiz Mode
    if (quizGenState is AsyncActionState.Success) {
        val quiz = quizGenState.data
        ActiveQuickFireQuiz(
            quiz = quiz,
            cardsById = langCards.associateBy { it.id },
            accent = accent,
            onSpeak = { text -> audio.speak(text, activeLang.localeTag) },
            onRateCard = onRateCard,
            onFinish = { correct, cardIds, skills ->
                onFinishQuiz(quiz.questions.size, correct, cardIds, skills)
                onResetQuiz()
            },
            onCancel = onResetQuiz
        )
        return
    }

    var filter by remember { mutableStateOf("due") }
    val displayedCards = when (filter) {
        "due" -> dueCards
        "grammar" -> langCards.filter { it.cardType == "grammar" }
        "vocab" -> langCards.filter { it.cardType != "grammar" }
        else -> langCards
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Spaced Repetition",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Daily quick-fire quizzes built from challenging words and grammar extracted out of your Gemini lessons.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LanguageSwitcherPill(activeLanguage = activeLang, onSelect = onSwitchLanguage)
            }
        }

        // Launch Quiz Hero Card
        item {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${dueCards.size} due now",
                                style = MaterialTheme.typography.headlineSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${langCards.size} total ${activeLang.displayName} cards in deck",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Filled.Replay, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                    }

                    if (quizGenState is AsyncActionState.Error) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = quizGenState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    val loading = quizGenState is AsyncActionState.Loading
                    Button(
                        onClick = onGenerateQuiz,
                        enabled = !loading && langCards.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("start_quick_fire_quiz_button")
                    ) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Building adaptive quiz...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (dueCards.isNotEmpty()) "Start Quick-Fire Quiz" else "Practice Early")
                        }
                    }
                }
            }
        }

        // Deck Filters
        item {
            LazyRow(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "due" to "Due (${dueCards.size})",
                    "all" to "All (${langCards.size})",
                    "grammar" to "Grammar",
                    "vocab" to "Vocab & Phrases"
                )
                items(tabs) { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (displayedCards.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (langCards.isEmpty()) "Your deck is empty" else "No cards in this filter",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (langCards.isEmpty()) {
                                "Generate a daily lesson on the Today tab and challenging words and grammar will appear here automatically."
                            } else {
                                "Switch filters above to browse your full ${activeLang.displayName} deck."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(displayedCards, key = { it.id }) { card ->
                ReviewDeckCard(
                    card = card,
                    accent = accent,
                    showTranslit = profile.showTransliteration,
                    onSpeak = { audio.speak(card.term, activeLang.localeTag) },
                    onRate = { rating -> onRateCard(card, rating) },
                    onDelete = { onDeleteCard(card.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun ReviewDeckCard(
    card: ReviewCard,
    accent: Color,
    showTranslit: Boolean,
    onSpeak: () -> Unit,
    onRate: (ReviewRating) -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (card.cardType == "grammar") OchreGold.copy(alpha = 0.14f) else accent.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = card.cardType.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (card.cardType == "grammar") OchreGold else accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = if (card.isDue()) "DUE" else "${card.intervalDays}d interval",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (card.isDue()) MaterialTheme.colorScheme.error else SageGreen
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(card.term, style = MaterialTheme.typography.titleMedium)
                    if (showTranslit && card.transliteration.isNotBlank()) {
                        Text(
                            text = card.transliteration,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onSpeak) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen to term", tint = accent)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove card", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (expanded) {
                Text(card.meaning, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (card.exampleSentence.isNotBlank()) {
                    Text(card.exampleSentence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (card.grammarNote.isNotBlank()) {
                    Text("Note: ${card.grammarNote}", style = MaterialTheme.typography.bodySmall, color = accent)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReviewRating.entries.forEach { rating ->
                        val nextLabel = Sm2Scheduler.formatIntervalPreview(
                            card.easeFactor,
                            card.intervalDays.toInt(),
                            card.repetitions.toInt(),
                            card.lapses.toInt(),
                            rating
                        )
                        OutlinedButton(
                            onClick = { onRate(rating) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(rating.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(nextLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
                Text("Tap to reveal meaning & reschedule", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ActiveQuickFireQuiz(
    quiz: ReviewQuiz,
    cardsById: Map<String, ReviewCard>,
    accent: Color,
    onSpeak: (String) -> Unit,
    onRateCard: (ReviewCard, ReviewRating) -> Unit,
    onFinish: (correctCount: Int, cardIds: List<String>, skills: List<String>) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler { onCancel() }

    var index by remember { mutableIntStateOf(0) }
    var selectedOption by remember(index) { mutableIntStateOf(-1) }
    var correctCount by remember { mutableIntStateOf(0) }
    val reviewedIds = remember { mutableStateListOf<String>() }
    val practicedSkills = remember { mutableStateListOf<String>() }

    val question = quiz.questions[index]
    val progress = ((index + 1).toFloat() / quiz.questions.size.toFloat()).coerceIn(0f, 1f)
    val card = cardsById[question.cardId]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(quiz.title, style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp)) {
                    Text("Exit")
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                            Text(
                                text = "${question.questionMode.replace("_", " ").uppercase()} • ${index + 1}/${quiz.questions.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(onClick = { onSpeak(question.audioText) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Play audio clue", tint = accent)
                        }
                    }

                    Text(question.prompt, style = MaterialTheme.typography.headlineSmall)

                    question.options.forEachIndexed { optIdx, option ->
                        val answered = selectedOption >= 0
                        val isCorrect = optIdx == question.correctIndex
                        val isSelected = optIdx == selectedOption
                        val bg = when {
                            answered && isCorrect -> SageGreen.copy(alpha = 0.16f)
                            answered && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !answered) {
                                    selectedOption = optIdx
                                    val right = optIdx == question.correctIndex
                                    if (right) correctCount++
                                    reviewedIds.add(question.cardId)
                                    practicedSkills.add(question.skillType)
                                    card?.let {
                                        onRateCard(it, if (right) ReviewRating.GOOD else ReviewRating.AGAIN)
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            border = BorderStroke(
                                1.dp,
                                if (answered && isCorrect) SageGreen else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }

                    if (selectedOption >= 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${question.targetTerm} — ${question.meaning}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent
                                )
                                Text(question.explanation, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Button(
                            onClick = {
                                if (index < quiz.questions.lastIndex) {
                                    index++
                                } else {
                                    onFinish(correctCount, reviewedIds.toList(), practicedSkills.toList())
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text(if (index < quiz.questions.lastIndex) "Next question" else "Finish quiz")
                        }
                    }
                }
            }
        }
    }
}
