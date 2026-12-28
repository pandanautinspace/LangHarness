package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.audio.rememberLanguageAudioController
import com.example.data.model.AiStrategyEvolution
import com.example.data.model.AsyncActionState
import com.example.data.model.CefrLevel
import com.example.data.model.DailyLesson
import com.example.data.model.MilestoneBadge
import com.example.data.model.ProgressionRank
import com.example.data.model.ReviewCard
import com.example.data.model.ReviewSession
import com.example.data.model.SkillLevelMaps
import com.example.data.model.SkillType
import com.example.data.model.StudyLanguage
import com.example.data.model.UserProfile
import com.example.ui.components.CefrBadge
import com.example.ui.components.LanguageSwitcherPill
import com.example.ui.components.SkillRadarChart
import com.example.ui.components.languageAccent
import com.example.ui.theme.FrenchCobalt
import com.example.ui.theme.OchreGold
import com.example.ui.theme.RussianTerracotta
import com.example.ui.theme.SageGreen
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(
    profile: UserProfile,
    lessons: List<DailyLesson>,
    reviewCards: List<ReviewCard>,
    reviewSessions: List<ReviewSession>,
    strategyState: AsyncActionState<AiStrategyEvolution>,
    onSwitchLanguage: (StudyLanguage) -> Unit,
    onSaveLevels: (StudyLanguage, Map<String, Int>) -> Unit,
    onEvolveStrategy: () -> Unit,
    onSavePromptDirectives: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenRealContentLab: (String) -> Unit
) {
    val activeLang = profile.currentLanguage()
    val accent = languageAccent(activeLang)
    val storedLevels = profile.levelsFor(activeLang)
    val audio = rememberLanguageAudioController()

    val editableLevels = remember(activeLang) {
        mutableStateMapOf<String, Int>().apply { putAll(storedLevels) }
    }
    LaunchedEffect(activeLang, storedLevels) {
        editableLevels.clear()
        editableLevels.putAll(storedLevels)
    }

    var sectionTab by remember { mutableStateOf("journey") } // "journey", "coach", "vocab", "lessons"
    var vocabQuery by remember { mutableStateOf("") }
    var vocabLangFilter by remember { mutableStateOf("all") }
    var lessonLangFilter by remember { mutableStateOf("all") }
    var directivesDraft by remember(profile.aiPromptDirectives) { mutableStateOf(profile.aiPromptDirectives) }
    var showDirectiveEditor by remember { mutableStateOf(false) }

    val rank = ProgressionRank.fromXp(profile.xpTotal)
    val ruCompleted = lessons.count { it.language == "ru" && it.status == "completed" }
    val frCompleted = lessons.count { it.language == "fr" && it.status == "completed" }
    val masteredWords = reviewCards.count { it.intervalDays >= 6 }

    val badges = remember(profile.streakCount, profile.totalLessonsCompleted, ruCompleted, frCompleted, masteredWords) {
        listOf(
            MilestoneBadge("first", "First Step", "1 lesson done", profile.totalLessonsCompleted >= 1),
            MilestoneBadge("bilingual", "Dual Tongue", "Both RU & FR", ruCompleted >= 1 && frCompleted >= 1),
            MilestoneBadge("streak3", "Warm Flame", "3-day streak", profile.longestStreak >= 3),
            MilestoneBadge("streak7", "Iron Habit", "7-day streak", profile.longestStreak >= 7),
            MilestoneBadge("words10", "Word Collector", "10+ SRS cards", reviewCards.size >= 10),
            MilestoneBadge("master15", "Memory Lock", "15 mastered", masteredWords >= 15)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Gamified XP & Streak Hero Card
        item {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    RussianTerracotta.copy(alpha = 0.08f),
                                    MaterialTheme.colorScheme.surface,
                                    FrenchCobalt.copy(alpha = 0.09f)
                                )
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LEVEL ${rank.levelNumber} • ${rank.title.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OchreGold,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${profile.xpTotal} XP",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = OchreGold.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.LocalFireDepartment, contentDescription = "Streak", tint = OchreGold, modifier = Modifier.size(20.dp))
                                Text("${profile.streakCount}d", style = MaterialTheme.typography.titleMedium, color = OchreGold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { rank.progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = OchreGold,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    // 7-Day Flame Week Strip
                    WeekFlameStrip(activeDateKeys = profile.activeDateKeys.toSet())

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniCountPill("RU Done", "$ruCompleted", RussianTerracotta, Modifier.weight(1f))
                        MiniCountPill("FR Done", "$frCompleted", FrenchCobalt, Modifier.weight(1f))
                        MiniCountPill("Vocab", "${reviewCards.size}", SageGreen, Modifier.weight(1f))
                    }
                }
            }
        }

        // Section Chips
        item {
            LazyRow(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "journey" to "Progression",
                    "coach" to "AI Strategy",
                    "vocab" to "Master Vocab (${reviewCards.size})",
                    "lessons" to "Lessons (${lessons.count { it.status == "completed" }})"
                )
                items(tabs) { (key, label) ->
                    FilterChip(
                        selected = sectionTab == key,
                        onClick = { sectionTab = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("progress_tab_$key")
                    )
                }
            }
        }

        when (sectionTab) {
            "journey" -> {
                // Badges Grid
                item {
                    Surface(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = OchreGold, modifier = Modifier.size(20.dp))
                                Text("Milestones", style = MaterialTheme.typography.titleMedium)
                            }
                            badges.chunked(3).forEach { row ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { badge ->
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (badge.unlocked) OchreGold.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                            border = if (badge.unlocked) BorderStroke(1.dp, OchreGold.copy(alpha = 0.5f)) else null
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.EmojiEvents,
                                                    contentDescription = badge.title,
                                                    tint = if (badge.unlocked) OchreGold else MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(badge.title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(badge.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Radar Chart + Independent Level Sliders
                item {
                    Surface(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LanguageSwitcherPill(activeLanguage = activeLang, onSelect = onSwitchLanguage)
                                CefrBadge(level = SkillLevelMaps.averageLevel(storedLevels), accent = accent)
                            }
                            SkillRadarChart(levels = storedLevels, accentColor = accent)
                            SkillType.entries.forEach { skill ->
                                val valScore = editableLevels[skill.key] ?: 30
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(skill.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        CefrBadge(level = CefrLevel.fromScore(valScore), accent = accent)
                                    }
                                    Slider(
                                        value = valScore.toFloat(),
                                        onValueChange = { editableLevels[skill.key] = it.roundToInt() },
                                        valueRange = 0f..599f,
                                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                                    )
                                }
                            }
                            Button(
                                onClick = { onSaveLevels(activeLang, editableLevels.toMap()) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_skill_levels_button")
                            ) {
                                Text("Save ${activeLang.displayName} levels")
                            }
                        }
                    }
                }
            }

            "coach" -> {
                // Self-Evolving AI Strategy Lab
                item {
                    Surface(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Psychology, contentDescription = null, tint = accent)
                                    Text("Self-Evolving AI Strategy", style = MaterialTheme.typography.titleMedium)
                                }
                                Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                                    Text(
                                        text = "v${profile.strategyVersion}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Text(
                                text = profile.aiStrategySummary.ifBlank {
                                    "Gemini can study your completed lessons, weak skills, and SRS lapses to rewrite its own prompt instructions for smarter future lessons."
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )

                            if (profile.aiEncouragement.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SageGreen.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = profile.aiEncouragement,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SageGreen,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (strategyState is AsyncActionState.Error) {
                                Text(strategyState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }

                            val evolving = strategyState is AsyncActionState.Loading
                            Button(
                                onClick = onEvolveStrategy,
                                enabled = !evolving,
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("evolve_strategy_button")
                            ) {
                                if (evolving) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Analyzing history & rewriting prompts...")
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Evolve AI Strategy")
                                }
                            }

                            if (strategyState is AsyncActionState.Success) {
                                val evo = strategyState.data
                                if (evo.suggestedContentTopic.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { onOpenRealContentLab(evo.suggestedContentTopic) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Break down: ${evo.suggestedContentTopic.take(28)}")
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Self-Modified Prompt Directives Inspector
                item {
                    Surface(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Active Prompt Directives", style = MaterialTheme.typography.titleSmall)
                                OutlinedButton(onClick = { showDirectiveEditor = !showDirectiveEditor }) {
                                    Text(if (showDirectiveEditor) "Close" else "Edit")
                                }
                            }
                            if (showDirectiveEditor) {
                                OutlinedTextField(
                                    value = directivesDraft,
                                    onValueChange = { directivesDraft = it },
                                    minLines = 4,
                                    label = { Text("Injected verbatim into future Gemini lessons") },
                                    modifier = Modifier.fillMaxWidth().testTag("prompt_directives_field"),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = {
                                        onSavePromptDirectives(directivesDraft)
                                        showDirectiveEditor = false
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Save directives")
                                }
                            } else {
                                Text(
                                    text = profile.aiPromptDirectives.ifBlank { "No custom prompt directives yet. Tap \"Evolve AI Strategy\" above to generate your first adaptive prompt profile." },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Live Coach Touchpoint Transparency Card
                item {
                    val hasDirectives = profile.aiPromptDirectives.isNotBlank()
                    val hasEncouragement = profile.aiEncouragement.isNotBlank()
                    Surface(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Where Coach v${profile.strategyVersion} applies", style = MaterialTheme.typography.titleSmall)
                                if (profile.recommendedFocusSkill.isNotBlank()) {
                                    Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                                        Text(
                                            text = "Focus: ${profile.recommendedFocusSkill.replaceFirstChar { it.uppercase() }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            val touchpoints = listOf(
                                "Daily lessons" to hasDirectives,
                                "Writing evaluation" to hasDirectives,
                                "Speaking audio coach" to hasDirectives,
                                "Quick-fire SRS quizzes" to hasDirectives,
                                "Real Content Lab" to hasDirectives,
                                "Streak notifications" to hasEncouragement
                            )
                            touchpoints.forEach { (label, active) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = if (active) "Active" else "Default",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) SageGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Real Content Breakdown shortcut
                item {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .clickable { onOpenRealContentLab("") }
                            .testTag("open_real_content_lab_card"),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, FrenchCobalt.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.MenuBook, contentDescription = null, tint = FrenchCobalt, modifier = Modifier.size(26.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Real Content Breakdown Lab", style = MaterialTheme.typography.titleSmall)
                                Text("Paste any book excerpt or article in Russian or French to dissect it and add cards to SRS.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            "vocab" -> {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = vocabQuery,
                            onValueChange = { vocabQuery = it },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            placeholder = { Text("Search Russian or French words...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("master_vocab_search")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("all" to "All", "ru" to "Русский", "fr" to "Français", "mastered" to "Mastered").forEach { (key, label) ->
                                FilterChip(selected = vocabLangFilter == key, onClick = { vocabLangFilter = key }, label = { Text(label) })
                            }
                        }
                    }
                }
                val filteredVocab = reviewCards.filter { card ->
                    val matchesLang = when (vocabLangFilter) {
                        "ru" -> card.language == "ru"
                        "fr" -> card.language == "fr"
                        "mastered" -> card.intervalDays >= 6
                        else -> true
                    }
                    val matchesQuery = vocabQuery.isBlank() ||
                        card.term.contains(vocabQuery, ignoreCase = true) ||
                        card.meaning.contains(vocabQuery, ignoreCase = true) ||
                        card.transliteration.contains(vocabQuery, ignoreCase = true)
                    matchesLang && matchesQuery
                }
                if (filteredVocab.isEmpty()) {
                    item {
                        Text(
                            text = "No vocabulary words match yet. Complete a lesson or analyze a real-world passage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(filteredVocab, key = { it.id }) { card ->
                        val cardAccent = if (card.language == "ru") RussianTerracotta else FrenchCobalt
                        Surface(
                            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = cardAccent.copy(alpha = 0.14f)) {
                                    Text(
                                        text = card.language.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cardAccent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(card.term, style = MaterialTheme.typography.titleSmall)
                                    Text(card.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${card.cardType} • ${card.intervalDays}d interval", style = MaterialTheme.typography.labelSmall, color = if (card.intervalDays >= 6) SageGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { audio.speak(card.term, card.studyLanguage().localeTag) }) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak", tint = cardAccent)
                                }
                            }
                        }
                    }
                }
            }

            "lessons" -> {
                item {
                    Row(
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("all" to "All (${lessons.size})", "ru" to "Русский ($ruCompleted)", "fr" to "Français ($frCompleted)").forEach { (key, label) ->
                            FilterChip(selected = lessonLangFilter == key, onClick = { lessonLangFilter = key }, label = { Text(label) })
                        }
                    }
                }
                val filteredLessons = lessons.filter {
                    lessonLangFilter == "all" || it.language == lessonLangFilter
                }
                if (filteredLessons.isEmpty()) {
                    item {
                        Text(
                            text = "No lessons recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(filteredLessons, key = { it.id }) { lesson ->
                        val lAccent = if (lesson.language == "ru") RussianTerracotta else FrenchCobalt
                        Surface(
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .clickable { onOpenLesson(lesson.id) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = if (lesson.status == "completed") SageGreen else lAccent
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lesson.topicTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${lesson.language.uppercase()} • ${lesson.dateKey} • ${lesson.status}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                lesson.overallScore?.let { s ->
                                    Text("$s%", style = MaterialTheme.typography.titleSmall, color = SageGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun WeekFlameStrip(activeDateKeys: Set<String>) {
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.US) }
    val days = remember {
        (6 downTo 0).map { offset ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -offset)
            dateFmt.format(cal.time) to dayFmt.format(cal.time).take(1)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        days.forEach { (dateKey, letter) ->
            val active = dateKey in activeDateKeys
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (active) OchreGold else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (active) {
                        Icon(Icons.Filled.LocalFireDepartment, contentDescription = "Active day", tint = Color.White, modifier = Modifier.size(18.dp))
                    } else {
                        Text(letter, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(letter, style = MaterialTheme.typography.labelSmall, color = if (active) OchreGold else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MiniCountPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.1f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
