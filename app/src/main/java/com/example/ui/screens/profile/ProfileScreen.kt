package com.example.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MindForgeSubjects
import com.example.data.local.ExplanationLevel
import com.example.ui.components.MindForgeCard
import com.example.ui.components.MindForgeLogoBadge
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.SettingsViewModel
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var nameDraft by remember { mutableStateOf(prefs.learnerName) }
    var showWipeDialog by remember { mutableStateOf(false) }
    var wipeBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prefs.learnerName) {
        nameDraft = prefs.learnerName
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MindForgeLogoBadge(size = 54.dp)
                Column {
                    Text(
                        text = prefs.learnerName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Aevyra — Understand More. Achieve Further.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Learner Identity & Daily Goal
        item {
            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                Text("Learner Profile", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { viewModel.setLearnerName(nameDraft) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save name", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Daily Study Goal", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "${prefs.dailyGoalMinutes} min/day",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanSpark,
                    )
                }
                Slider(
                    value = prefs.dailyGoalMinutes.toFloat(),
                    onValueChange = { viewModel.setDailyGoal(it.toInt()) },
                    valueRange = 15f..180f,
                    steps = 10,
                )
            }
        }

        // Appearance & Reading Comfort
        item {
            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                Text("Appearance & Accessibility", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeOptionChip(
                        label = "Dark",
                        icon = Icons.Rounded.DarkMode,
                        selected = prefs.themeMode == ThemeMode.DARK,
                        onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f).testTag("theme_dark_chip"),
                    )
                    ThemeOptionChip(
                        label = "Light",
                        icon = Icons.Rounded.LightMode,
                        selected = prefs.themeMode == ThemeMode.LIGHT,
                        onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f).testTag("theme_light_chip"),
                    )
                    ThemeOptionChip(
                        label = "System",
                        icon = Icons.Rounded.SettingsBrightness,
                        selected = prefs.themeMode == ThemeMode.SYSTEM,
                        onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f).testTag("theme_system_chip"),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Reading Text Size", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "${(prefs.textScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanSpark,
                    )
                }
                Slider(
                    value = prefs.textScale,
                    onValueChange = { viewModel.setTextScale((it * 20).roundToInt() / 20f) },
                    valueRange = 0.85f..1.25f,
                    steps = 7,
                    modifier = Modifier.testTag("text_scale_slider"),
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Haptic Feedback", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Subtle touch response on tutor actions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.hapticsEnabled,
                        onCheckedChange = viewModel::setHapticsEnabled,
                        modifier = Modifier.testTag("haptics_toggle"),
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Study Reminder Preference", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Saves your preference locally (OS push scheduling not yet enabled)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.remindersEnabled,
                        onCheckedChange = viewModel::setRemindersEnabled,
                        modifier = Modifier.testTag("reminders_toggle"),
                    )
                }
            }
        }

        // Default AI Tutor Preferences
        item {
            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                Text("AI Tutor Defaults", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Text("Explanation Level", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExplanationLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = prefs.defaultTutorLevel == lvl,
                            onClick = { viewModel.setDefaultTutorLevel(lvl) },
                            label = { Text(lvl.label) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Default Subject", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MindForgeSubjects.all) { subj ->
                        FilterChip(
                            selected = prefs.defaultSubject == subj,
                            onClick = { viewModel.setDefaultSubject(subj) },
                            label = { Text(subj) },
                        )
                    }
                }
            }
        }

        // Privacy & Security Transparency Card
        item {
            MindForgeCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MindForgeTokens.colors.success.copy(alpha = 0.4f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MindForgeTokens.colors.success,
                        modifier = Modifier.size(20.dp),
                    )
                    Text("Privacy & Data Handling", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "• All imported PDFs, notes, quizzes, maps, and sessions are stored privately on your device using Room Database.\n" +
                        "• Aevyra requests zero broad storage permissions — files are opened only via Android's document picker.\n" +
                        "• Documents are never uploaded automatically. Content is sent to Gemini only when you tap a Generate, Quiz, Map, or Tutor action.\n" +
                        "• AI calls are secured via Firebase AI Logic and App Check attestation — no API key is bundled in the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Data Control
        item {
            MindForgeCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
            ) {
                Text("Local Data Control", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Permanently remove all saved study materials, PDF copies, generated notes, quizzes, maps, chat history, search history, and session logs from this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showWipeDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wipe_all_data_button"),
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Delete All Saved Data")
                }
                if (wipeBanner != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = wipeBanner!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MindForgeTokens.colors.success,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("Delete all saved study data?") },
            text = { Text("This action permanently clears your Room database and imported local PDFs. It cannot be undone.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.wipeAllData {
                            wipeBanner = "All local study data has been cleared."
                        }
                        showWipeDialog = false
                    },
                ) {
                    Text("Delete Everything")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ThemeOptionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
        },
        modifier = modifier,
    )
}
