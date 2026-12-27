package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import com.example.data.firebase.performSignOut
import com.example.data.model.UserProfile
import com.example.data.notifications.StudyReminderScheduler
import kotlin.math.roundToInt

private val SETTINGS_INTERESTS = listOf(
    "Travel", "Café & Food", "Literature", "Cinema",
    "Daily Life", "History", "Music", "Work & Tech", "Art", "Nature"
)

private val REMINDER_HOURS = listOf(
    8 to "08:00",
    13 to "13:00",
    19 to "19:00",
    21 to "21:00"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfile,
    onSavePreferences: (dailyMinutes: Int, showTranslit: Boolean, showStress: Boolean, interests: List<String>) -> Unit,
    onSaveReminder: (enabled: Boolean, hour: Int) -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var dailyGoal by remember(profile.dailyGoalMinutes) { mutableIntStateOf(profile.dailyGoalMinutes.toInt()) }
    var showTranslit by remember(profile.showTransliteration) { mutableStateOf(profile.showTransliteration) }
    var showStress by remember(profile.showStressMarks) { mutableStateOf(profile.showStressMarks) }
    var interests by remember(profile.interests) { mutableStateOf(profile.interests.toSet()) }

    var reminderEnabled by remember(profile.reminderEnabled) { mutableStateOf(profile.reminderEnabled) }
    var reminderHour by remember(profile.reminderHour) { mutableIntStateOf(profile.reminderHour.toInt()) }
    var notificationStatusNote by remember { mutableStateOf<String?>(null) }
    var pendingPreviewAfterPermission by remember { mutableStateOf(false) }

    val reminderTitle = if (profile.streakCount > 0) {
        "Keep your ${profile.streakCount}-day streak alive"
    } else {
        "Your daily Russian & French lesson awaits"
    }
    val reminderBody = profile.aiEncouragement.ifBlank {
        "A focused session today reinforces your weakest skills."
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun applyReminder(enabled: Boolean, hour: Int) {
        reminderEnabled = enabled
        reminderHour = hour
        onSaveReminder(enabled, hour)
        if (enabled) {
            StudyReminderScheduler.scheduleDailyReminder(context, hour, reminderTitle, reminderBody)
            val label = REMINDER_HOURS.firstOrNull { it.first == hour }?.second ?: "${hour}:00"
            notificationStatusNote = "Scheduled daily around $label."
        } else {
            StudyReminderScheduler.cancelDailyReminder(context)
            notificationStatusNote = "Daily reminders turned off."
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingPreviewAfterPermission) {
                pendingPreviewAfterPermission = false
                val sent = StudyReminderScheduler.showImmediateNotification(context, reminderTitle, reminderBody)
                notificationStatusNote = if (sent) "Preview notification sent." else "Could not post notification."
            } else {
                applyReminder(true, reminderHour)
            }
        } else {
            pendingPreviewAfterPermission = false
            reminderEnabled = false
            onSaveReminder(false, reminderHour)
            StudyReminderScheduler.cancelDailyReminder(context)
            notificationStatusNote = "Notification permission denied. Enable it in system settings for streak alerts."
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                Text("Preferences", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Shape how Gemini builds your daily Russian and French lessons.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Daily lesson duration", style = MaterialTheme.typography.titleSmall)
                        Text("$dailyGoal min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    }
                    Slider(
                        value = dailyGoal.toFloat(),
                        onValueChange = { dailyGoal = (it / 5f).roundToInt() * 5 },
                        valueRange = 5f..45f,
                        steps = 7
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Russian transliteration", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Show Latin reading guide by default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = showTranslit, onCheckedChange = { showTranslit = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Russian stress marks", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Ask Gemini to add accent marks on vowels", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = showStress, onCheckedChange = { showStress = it })
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily streak reminders", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Uses your AI coach encouragement to keep streaks going",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = reminderEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    if (hasNotificationPermission()) {
                                        applyReminder(true, reminderHour)
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        pendingPreviewAfterPermission = false
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    applyReminder(false, reminderHour)
                                }
                            },
                            modifier = Modifier.testTag("reminder_toggle_switch")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        REMINDER_HOURS.forEach { (hour, label) ->
                            val selected = reminderHour == hour
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (reminderEnabled && hasNotificationPermission()) {
                                        applyReminder(true, hour)
                                    } else {
                                        reminderHour = hour
                                        onSaveReminder(reminderEnabled, hour)
                                        notificationStatusNote = "Preferred time set to $label."
                                    }
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("reminder_hour_$hour")
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (hasNotificationPermission()) {
                                val sent = StudyReminderScheduler.showImmediateNotification(
                                    context,
                                    reminderTitle,
                                    reminderBody
                                )
                                notificationStatusNote = if (sent) "Preview notification sent." else "Notifications are disabled."
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pendingPreviewAfterPermission = true
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_notification_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send preview notification")
                    }

                    notificationStatusNote?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Lesson themes", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SETTINGS_INTERESTS.forEach { topic ->
                            val selected = topic in interests
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    interests = if (selected && interests.size > 1) interests - topic
                                    else interests + topic
                                },
                                label = { Text(topic) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { onSavePreferences(dailyGoal, showTranslit, showStress, interests.toList()) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_preferences_button")
                    ) {
                        Text("Save preferences")
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = profile.displayName.ifBlank { "Google Account connected" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            performSignOut(credentialManager, scope, onSignOutComplete = onSignedOut)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign out")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

