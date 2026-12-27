package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CefrLevel
import com.example.data.model.SkillLevelMaps
import com.example.data.model.SkillType
import com.example.data.model.StudyLanguage
import com.example.ui.components.CefrBadge
import com.example.ui.components.LanguageSwitcherPill
import com.example.ui.components.languageAccent
import kotlin.math.roundToInt

private val AVAILABLE_INTERESTS = listOf(
    "Travel", "Café & Food", "Literature", "Cinema",
    "Daily Life", "History", "Music", "Work & Tech", "Art", "Nature"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onSave: (
        activeLanguage: StudyLanguage,
        dailyGoalMinutes: Int,
        showTransliteration: Boolean,
        showStressMarks: Boolean,
        interests: List<String>,
        russianLevels: Map<String, Int>,
        frenchLevels: Map<String, Int>
    ) -> Unit
) {
    var activeLanguage by remember { mutableStateOf(StudyLanguage.RUSSIAN) }
    var editingLang by remember { mutableStateOf(StudyLanguage.RUSSIAN) }
    var dailyGoalMinutes by remember { mutableIntStateOf(15) }
    var showTransliteration by remember { mutableStateOf(true) }
    var showStressMarks by remember { mutableStateOf(true) }
    var selectedInterests by remember { mutableStateOf(setOf("Travel", "Café & Food", "Daily Life")) }

    val ruLevels = remember {
        mutableStateMapOf<String, Int>().apply { putAll(SkillLevelMaps.defaultMap(30)) }
    }
    val frLevels = remember {
        mutableStateMapOf<String, Int>().apply { putAll(SkillLevelMaps.defaultMap(30)) }
    }

    val currentMap = if (editingLang == StudyLanguage.RUSSIAN) ruLevels else frLevels
    val accent = languageAccent(editingLang)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
            Text(
                text = "Tailor your starting levels",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Your reading, listening, writing, speaking, and grammar can all start at different levels — Gemini adapts each section separately.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                LanguageSwitcherPill(
                    activeLanguage = editingLang,
                    onSelect = {
                        editingLang = it
                        activeLanguage = it
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${editingLang.displayName} skill levels",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SkillType.entries.forEach { skill ->
                        val score = currentMap[skill.key] ?: 30
                        val cefr = CefrLevel.fromScore(score)
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = skill.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = cefr.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CefrBadge(level = cefr, accent = accent)
                                }
                            }
                            Slider(
                                value = score.toFloat(),
                                onValueChange = { currentMap[skill.key] = it.roundToInt() },
                                valueRange = 0f..550f,
                                steps = 10,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent
                                ),
                                modifier = Modifier.testTag("onboarding_slider_${editingLang.code}_${skill.key}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Daily Goal & Russian Display Options
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily lesson pace",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "$dailyGoalMinutes min / day",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Slider(
                        value = dailyGoalMinutes.toFloat(),
                        onValueChange = { dailyGoalMinutes = (it / 5f).roundToInt() * 5 },
                        valueRange = 5f..45f,
                        steps = 7
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Russian transliteration", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Show Latin reading guides", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = showTransliteration,
                            onCheckedChange = { showTransliteration = it }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Russian stress marks", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Highlight stressed vowels (молокó)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = showStressMarks,
                            onCheckedChange = { showStressMarks = it }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Topics you enjoy",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AVAILABLE_INTERESTS.forEach { topic ->
                    val selected = topic in selectedInterests
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedInterests = if (selected && selectedInterests.size > 1) {
                                selectedInterests - topic
                            } else {
                                selectedInterests + topic
                            }
                        },
                        label = { Text(topic) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    onSave(
                        activeLanguage,
                        dailyGoalMinutes,
                        showTransliteration,
                        showStressMarks,
                        selectedInterests.toList(),
                        ruLevels.toMap(),
                        frLevels.toMap()
                    )
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("complete_onboarding_button")
            ) {
                Text(
                    text = "Start learning",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
