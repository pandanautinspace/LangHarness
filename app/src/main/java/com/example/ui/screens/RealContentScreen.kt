package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.audio.rememberLanguageAudioController
import com.example.data.model.AsyncActionState
import com.example.data.model.RealContentBreakdown
import com.example.data.model.StudyLanguage
import com.example.data.model.UserProfile
import com.example.ui.components.LanguageSwitcherPill
import com.example.ui.components.languageAccent
import com.example.ui.theme.SageGreen

@Composable
fun RealContentScreen(
    profile: UserProfile,
    breakdownState: AsyncActionState<RealContentBreakdown>,
    suggestedTopic: String,
    onSwitchLanguage: (StudyLanguage) -> Unit,
    onAnalyze: (pastedText: String, topicIdea: String) -> Unit,
    onSaveToSrs: (RealContentBreakdown) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val activeLang = profile.currentLanguage()
    val accent = languageAccent(activeLang)
    val audio = rememberLanguageAudioController()

    var pastedText by remember { mutableStateOf("") }
    var topicIdea by remember(suggestedTopic) { mutableStateOf(suggestedTopic) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("breakdown_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Real Content Lab", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Break down books, essays, or excerpts into SRS cards",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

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
                LanguageSwitcherPill(activeLanguage = activeLang, onSelect = onSwitchLanguage)

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Paste a ${activeLang.displayName} passage or pick a theme", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = pastedText,
                            onValueChange = { pastedText = it },
                            label = { Text("Paste book excerpt, article, or lyric (optional)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("breakdown_paste_field"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = topicIdea,
                            onValueChange = { topicIdea = it },
                            label = { Text("Or generate a passage about...") },
                            placeholder = { Text(profile.interests.firstOrNull() ?: "Café & Literature") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("breakdown_topic_field"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        val loading = breakdownState is AsyncActionState.Loading
                        Button(
                            onClick = { onAnalyze(pastedText, topicIdea) },
                            enabled = !loading,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("analyze_content_button")
                        ) {
                            if (loading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Breaking down passage...")
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (pastedText.isNotBlank()) "Analyze this passage" else "Generate & break down")
                            }
                        }
                    }
                }

                when (breakdownState) {
                    is AsyncActionState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = breakdownState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    is AsyncActionState.Success -> {
                        val result = breakdownState.data
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                                        Text(
                                            text = "${result.sourceStyle.uppercase()} • ${result.estimatedCefr}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    OutlinedButton(onClick = onReset, shape = RoundedCornerShape(10.dp)) {
                                        Text("Clear")
                                    }
                                }
                                Text(result.title, style = MaterialTheme.typography.headlineSmall)
                                if (result.culturalContext.isNotBlank()) {
                                    Text(
                                        text = result.culturalContext,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                result.sentences.forEach { sentence ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = sentence.original,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(onClick = { audio.speak(sentence.original, result.language.localeTag) }) {
                                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen", tint = accent)
                                                }
                                            }
                                            if (profile.showTransliteration && sentence.transliteration.isNotBlank()) {
                                                Text(sentence.transliteration, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(sentence.translation, style = MaterialTheme.typography.bodyMedium)
                                            if (sentence.note.isNotBlank()) {
                                                Text("Note: ${sentence.note}", style = MaterialTheme.typography.bodySmall, color = accent)
                                            }
                                        }
                                    }
                                }

                                if (result.keyItems.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Extracted vocabulary & grammar (${result.keyItems.size})", style = MaterialTheme.typography.titleSmall)
                                    result.keyItems.forEach { item ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = SageGreen.copy(alpha = 0.1f)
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
                                                Text(item.cardType.uppercase(), style = MaterialTheme.typography.labelSmall, color = SageGreen, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { onSaveToSrs(result) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SageGreen),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_breakdown_srs_button")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save all to Spaced Repetition Deck")
                                    }
                                }
                            }
                        }
                    }
                    else -> {}
                }
            }
        }
    }
}
