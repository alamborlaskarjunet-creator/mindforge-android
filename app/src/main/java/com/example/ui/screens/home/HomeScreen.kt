package com.example.ui.screens.home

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.MaterialSourceType
import com.example.data.local.StudyMaterial
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MindForgeCard
import com.example.ui.components.MindForgeLogoBadge
import com.example.ui.components.ProgressRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatTile
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.HomeViewModel
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    isOnline: Boolean,
    onOpenSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenMaterial: (Long) -> Unit,
    onOpenTutor: () -> Unit,
    onOpenQuiz: () -> Unit,
    onOpenKnowledgeMap: () -> Unit,
    onOpenProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val goalProgress = if (state.dailyGoalMinutes > 0) {
        (state.minutesToday.toFloat() / state.dailyGoalMinutes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Aevyra Brand Header + Search Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    MindForgeLogoBadge(size = 44.dp)
                    Column {
                        Text(
                            text = "Aevyra",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "$greeting, ${state.learnerName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.streakDays > 0) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MindForgeTokens.colors.warningContainer,
                            border = BorderStroke(1.dp, MindForgeTokens.colors.warning.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = "Streak",
                                    tint = MindForgeTokens.colors.warning,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "${state.streakDays}d",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MindForgeTokens.colors.warning,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("open_global_search_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search Aevyra",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }

        if (!isOnline) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MindForgeTokens.colors.warningContainer,
                    border = BorderStroke(1.dp, MindForgeTokens.colors.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = "Offline",
                            tint = MindForgeTokens.colors.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Offline mode — saved materials, notes, maps & quizzes remain accessible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MindForgeTokens.colors.warning,
                        )
                    }
                }
            }
        }

        // Daily Learning Progress Hero Card
        item {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_hero_neural)
            } else null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0A1024))
                    .clickable(onClick = onOpenProgress)
                    .testTag("daily_progress_card"),
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_neural,
                    contentDescription = "Aevyra daily learning banner",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xE8061326),
                                    Color(0xB8061326),
                                    Color(0x40061326),
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "UNDERSTAND MORE. ACHIEVE FURTHER.",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanSpark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${state.minutesToday} / ${state.dailyGoalMinutes} min",
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                        )
                        Text(
                            text = if (state.minutesToday >= state.dailyGoalMinutes) {
                                "Daily goal reached — keep building momentum."
                            } else {
                                "${(state.dailyGoalMinutes - state.minutesToday).coerceAtLeast(0)} min left to hit today's goal"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    ProgressRing(
                        progress = goalProgress,
                        size = 86.dp,
                        strokeWidth = 9.dp,
                        centerLabel = "${(goalProgress * 100).toInt()}%",
                        centerCaption = "today",
                    )
                }
            }
        }

        // Quick Tools Grid (2x2)
        item {
            SectionHeader(title = "Launch Workspace")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuickActionCard(
                        title = "AI Tutor",
                        subtitle = "Step-by-step help",
                        icon = Icons.Rounded.AutoAwesome,
                        accent = ElectricBlue,
                        modifier = Modifier.weight(1f).testTag("quick_ai_tutor"),
                        onClick = onOpenTutor,
                    )
                    QuickActionCard(
                        title = "ForgeNotes",
                        subtitle = "Import PDF & edit",
                        icon = Icons.Rounded.MenuBook,
                        accent = CyanSpark,
                        modifier = Modifier.weight(1f).testTag("quick_forgenotes"),
                        onClick = onOpenLibrary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuickActionCard(
                        title = "ForgeQuiz",
                        subtitle = "Practice & review",
                        icon = Icons.Rounded.Quiz,
                        accent = NeuralViolet,
                        modifier = Modifier.weight(1f).testTag("quick_forgequiz"),
                        onClick = onOpenQuiz,
                    )
                    QuickActionCard(
                        title = "KnowledgeMap",
                        subtitle = "Visual concept graph",
                        icon = Icons.Rounded.Hub,
                        accent = MintSuccess,
                        modifier = Modifier.weight(1f).testTag("quick_knowledgemap"),
                        onClick = onOpenKnowledgeMap,
                    )
                }
            }
        }

        // Continue Learning Section
        if (state.continueMaterial != null) {
            val mat = state.continueMaterial!!
            item {
                SectionHeader(title = "Continue Learning")
                Spacer(Modifier.height(8.dp))
                MindForgeCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("continue_learning_card"),
                    onClick = { onOpenMaterial(mat.id) },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SubjectTag(label = mat.subject)
                                if (mat.folder.isNotBlank()) {
                                    SubjectTag(label = mat.folder, accent = NeuralViolet)
                                }
                            }
                            Text(
                                text = mat.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${mat.sourceType} • ${if (mat.isCompleted) "Completed" else "In progress"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Resume study material",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Learning Statistics
        item {
            SectionHeader(
                title = "Learning Stats",
                actionLabel = "Analytics",
                onActionClick = onOpenProgress,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(
                    label = "Sessions",
                    value = "${state.totalSessions}",
                    icon = Icons.Rounded.Timer,
                    accent = ElectricBlue,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "Notes Saved",
                    value = "${state.totalNotes}",
                    icon = Icons.Rounded.Bolt,
                    accent = CyanSpark,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "Avg Quiz",
                    value = state.averageQuizScore?.let { "$it%" } ?: "—",
                    icon = Icons.Rounded.TrendingUp,
                    accent = NeuralViolet,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Recent Study Materials
        item {
            SectionHeader(
                title = "Recent Study Materials",
                actionLabel = if (state.recentMaterials.isNotEmpty()) "View all" else null,
                onActionClick = onOpenLibrary,
            )
        }

        if (state.recentMaterials.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "Start your Aevyra library",
                    subtitle = "Import a PDF, load a text file, or paste lecture notes to unlock grounded summaries, Q&A cards, quizzes, and concept maps.",
                    illustrationRes = R.drawable.img_empty_library,
                    actionLabel = "Open ForgeNotes",
                    onAction = onOpenLibrary,
                )
            }
        } else {
            items(state.recentMaterials, key = { it.id }) { mat ->
                RecentMaterialRow(material = mat, onClick = { onOpenMaterial(mat.id) })
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    MindForgeCard(
        modifier = modifier,
        onClick = onClick,
        borderColor = accent.copy(alpha = 0.28f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecentMaterialRow(
    material: StudyMaterial,
    onClick: () -> Unit,
) {
    val icon = when (material.sourceType) {
        MaterialSourceType.PDF.name -> Icons.Rounded.Description
        MaterialSourceType.FILE.name -> Icons.Rounded.MenuBook
        else -> Icons.Rounded.Bolt
    }
    val accent = when (material.sourceType) {
        MaterialSourceType.PDF.name -> NeuralViolet
        MaterialSourceType.FILE.name -> CyanSpark
        else -> ElectricBlue
    }
    MindForgeCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (material.isPinned) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = CyanSpark,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = material.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${material.subject} • ${material.sourceType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open material",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
