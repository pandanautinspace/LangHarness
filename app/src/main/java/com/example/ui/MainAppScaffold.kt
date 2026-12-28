package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AsyncActionState
import com.example.data.model.UiState
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LessonScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.RealContentScreen
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.LearningViewModel

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    TODAY("Today", Icons.Filled.Home, Icons.Outlined.Home, "nav_today"),
    REVIEW("Review", Icons.Filled.Replay, Icons.Outlined.Replay, "nav_review"),
    PROGRESS("Skills", Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_progress"),
    SETTINGS("Prefs", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_settings")
}

@Composable
fun MainAppScaffold(
    viewModel: LearningViewModel,
    onSignedOut: () -> Unit
) {
    val profileUi by viewModel.profileState.collectAsStateWithLifecycle()
    val lessons by viewModel.lessonsState.collectAsStateWithLifecycle()
    val reviewCards by viewModel.reviewCardsState.collectAsStateWithLifecycle()
    val reviewSessions by viewModel.reviewSessionsState.collectAsStateWithLifecycle()
    val lessonGenState by viewModel.lessonGenState.collectAsStateWithLifecycle()
    val writingEvalState by viewModel.writingEvalState.collectAsStateWithLifecycle()
    val speakingEvalState by viewModel.speakingEvalState.collectAsStateWithLifecycle()
    val quizGenState by viewModel.quizGenState.collectAsStateWithLifecycle()
    val strategyState by viewModel.strategyState.collectAsStateWithLifecycle()
    val breakdownState by viewModel.breakdownState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(MainTab.TODAY) }
    var activeLessonId by remember { mutableStateOf<String?>(null) }
    var showRealContentLab by remember { mutableStateOf(false) }
    var breakdownSuggestedTopic by remember { mutableStateOf("") }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Automatically open newly generated daily lesson
    LaunchedEffect(lessonGenState) {
        if (lessonGenState is AsyncActionState.Success) {
            activeLessonId = (lessonGenState as AsyncActionState.Success<String>).data
            viewModel.resetEvaluations()
            viewModel.resetLessonGenState()
        }
    }

    when (val state = profileUi) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return
            }

            if (!profile.onboardingDone) {
                OnboardingScreen(
                    onSave = { lang, minutes, translit, stress, interests, ruLevels, frLevels ->
                        viewModel.completeOnboarding(
                            activeLanguage = lang,
                            dailyGoalMinutes = minutes,
                            showTransliteration = translit,
                            showStressMarks = stress,
                            interests = interests,
                            russianLevels = ruLevels,
                            frenchLevels = frLevels
                        )
                    }
                )
                return
            }

            // Full-screen interactive Lesson runner
            val openLesson = activeLessonId?.let { id -> lessons.firstOrNull { it.id == id } }
            if (openLesson != null) {
                LessonScreen(
                    profile = profile,
                    lesson = openLesson,
                    writingEvalState = writingEvalState,
                    speakingEvalState = speakingEvalState,
                    onBack = {
                        activeLessonId = null
                        viewModel.resetEvaluations()
                    },
                    onMarkSection = { sectionKey ->
                        viewModel.markSectionCompleted(openLesson, sectionKey)
                    },
                    onEvaluateWriting = { submission ->
                        viewModel.evaluateWriting(profile, openLesson, submission)
                    },
                    onEvaluateSpeaking = { transcript ->
                        viewModel.evaluateSpeaking(profile, openLesson, transcript)
                    },
                    onEvaluateSpeakingAudio = { wavBytes ->
                        viewModel.evaluateSpeakingAudio(profile, openLesson, wavBytes)
                    },
                    onCompleteLesson = { rOk, lOk, gOk ->
                        viewModel.completeLesson(profile, openLesson, rOk, lOk, gOk)
                    }
                )
                return
            }

            // Full-screen Real Content Breakdown Lab
            if (showRealContentLab) {
                RealContentScreen(
                    profile = profile,
                    breakdownState = breakdownState,
                    suggestedTopic = breakdownSuggestedTopic,
                    onSwitchLanguage = viewModel::switchLanguage,
                    onAnalyze = { pasted, topic ->
                        viewModel.breakdownRealContent(profile, pasted, topic)
                    },
                    onSaveToSrs = viewModel::saveBreakdownItemsToSrs,
                    onReset = viewModel::resetBreakdownState,
                    onBack = {
                        showRealContentLab = false
                    }
                )
                return
            }

            val openContentLab: (String) -> Unit = { suggestion ->
                breakdownSuggestedTopic = suggestion
                showRealContentLab = true
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                if (useRail) {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            NavigationRail {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                TabContent(
                                    activeTab = activeTab,
                                    profile = profile,
                                    lessons = lessons,
                                    reviewCards = reviewCards,
                                    reviewSessions = reviewSessions,
                                    lessonGenState = lessonGenState,
                                    quizGenState = quizGenState,
                                    strategyState = strategyState,
                                    viewModel = viewModel,
                                    onOpenLesson = { id ->
                                        activeLessonId = id
                                        viewModel.resetEvaluations()
                                    },
                                    onOpenRealContentLab = openContentLab,
                                    onSwitchTab = { activeTab = it },
                                    onSignedOut = onSignedOut
                                )
                            }
                        }
                    }
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            TabContent(
                                activeTab = activeTab,
                                profile = profile,
                                lessons = lessons,
                                reviewCards = reviewCards,
                                reviewSessions = reviewSessions,
                                lessonGenState = lessonGenState,
                                quizGenState = quizGenState,
                                strategyState = strategyState,
                                viewModel = viewModel,
                                onOpenLesson = { id ->
                                    activeLessonId = id
                                    viewModel.resetEvaluations()
                                },
                                onOpenRealContentLab = openContentLab,
                                onSwitchTab = { activeTab = it },
                                onSignedOut = onSignedOut
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    activeTab: MainTab,
    profile: com.example.data.model.UserProfile,
    lessons: List<com.example.data.model.DailyLesson>,
    reviewCards: List<com.example.data.model.ReviewCard>,
    reviewSessions: List<com.example.data.model.ReviewSession>,
    lessonGenState: AsyncActionState<String>,
    quizGenState: AsyncActionState<com.example.data.model.ReviewQuiz>,
    strategyState: AsyncActionState<com.example.data.model.AiStrategyEvolution>,
    viewModel: LearningViewModel,
    onOpenLesson: (String) -> Unit,
    onOpenRealContentLab: (String) -> Unit,
    onSwitchTab: (MainTab) -> Unit,
    onSignedOut: () -> Unit
) {
    when (activeTab) {
        MainTab.TODAY -> HomeScreen(
            profile = profile,
            lessons = lessons,
            reviewCards = reviewCards,
            lessonGenState = lessonGenState,
            onSwitchLanguage = viewModel::switchLanguage,
            onGenerateLesson = { extra -> viewModel.generateDailyLesson(profile, forceExtra = extra) },
            onOpenLesson = onOpenLesson,
            onOpenReview = { onSwitchTab(MainTab.REVIEW) },
            onOpenProgress = { onSwitchTab(MainTab.PROGRESS) },
            onOpenRealContentLab = { onOpenRealContentLab("") }
        )
        MainTab.REVIEW -> ReviewScreen(
            profile = profile,
            reviewCards = reviewCards,
            quizGenState = quizGenState,
            onSwitchLanguage = viewModel::switchLanguage,
            onGenerateQuiz = { viewModel.generateQuickFireQuiz(profile) },
            onResetQuiz = viewModel::resetQuizGenState,
            onRateCard = viewModel::rateCard,
            onFinishQuiz = { total, correct, cardIds, skills ->
                viewModel.finishQuickFireQuiz(profile, profile.currentLanguage(), total, correct, cardIds, skills)
            },
            onDeleteCard = viewModel::deleteCard
        )
        MainTab.PROGRESS -> ProgressScreen(
            profile = profile,
            lessons = lessons,
            reviewCards = reviewCards,
            reviewSessions = reviewSessions,
            strategyState = strategyState,
            onSwitchLanguage = viewModel::switchLanguage,
            onSaveLevels = viewModel::updateSkillLevels,
            onEvolveStrategy = { viewModel.evolveStrategy(profile) },
            onSavePromptDirectives = viewModel::savePromptDirectives,
            onOpenLesson = onOpenLesson,
            onOpenRealContentLab = onOpenRealContentLab
        )
        MainTab.SETTINGS -> SettingsScreen(
            profile = profile,
            onSavePreferences = viewModel::updatePreferences,
            onSaveReminder = viewModel::saveReminderSettings,
            onSignedOut = onSignedOut
        )
    }
}
