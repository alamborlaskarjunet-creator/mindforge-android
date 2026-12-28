package com.example.ui.screens.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MindForgeCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatTile
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.DailyActivityBar
import com.example.ui.viewmodel.ProgressViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProgressScreen(
    viewModel: ProgressViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("progress_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Progress Intelligence",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Measured directly from your recorded sessions, saved chapters, and completed quizzes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Core Stats Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(
                        label = "Study Sessions",
                        value = "${state.totalSessions}",
                        icon = Icons.Rounded.Schedule,
                        accent = ElectricBlue,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Saved Chapters",
                        value = "${state.completedChapters}/${state.savedChapters}",
                        icon = Icons.Rounded.AutoStories,
                        accent = CyanSpark,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(
                        label = "Avg Quiz Score",
                        value = state.averageQuizScore?.let { "$it%" } ?: "—",
                        icon = Icons.Rounded.Quiz,
                        accent = NeuralViolet,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Current Streak",
                        value = "${state.streakDays}d",
                        icon = Icons.Rounded.LocalFireDepartment,
                        accent = MindForgeTokens.colors.warning,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Weekly Learning Activity Bar Chart
        item {
            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("7-Day Learning Activity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${state.totalMinutes} min total",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSpark,
                    )
                }
                Spacer(Modifier.height(14.dp))
                WeeklyActivityChart(bars = state.weeklyActivity)
            }
        }

        // Quiz Performance Line Chart (only when real attempts exist)
        item {
            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                Text("Quiz Performance Trend", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                if (state.recentQuizScores.isEmpty()) {
                    Text(
                        text = "No completed quizzes yet. Your accuracy trend will appear here after your first ForgeQuiz attempt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    QuizTrendChart(scores = state.recentQuizScores.map { it.scorePercent })
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Last ${state.recentQuizScores.size} completed quiz attempts (0%–100%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Topics Requiring Revision
        if (state.topicsNeedingRevision.isNotEmpty()) {
            item {
                MindForgeCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MindForgeTokens.colors.warning.copy(alpha = 0.45f),
                ) {
                    Text("Topics Requiring Revision", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Derived from concepts missed in your submitted quizzes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.topicsNeedingRevision.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = item.topic,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                SubjectTag(
                                    label = "${item.missCount} missed",
                                    accent = MindForgeTokens.colors.warning,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Recorded Sessions
        item {
            SectionHeader(title = "Recent Activity Log")
        }

        if (state.recentSessions.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No sessions logged yet",
                    subtitle = "Import notes, ask the AI Tutor, complete a ForgeQuiz, or build a KnowledgeMap to record real study progress.",
                    icon = Icons.Rounded.TrendingUp,
                )
            }
        } else {
            items(state.recentSessions, key = { it.id }) { session ->
                MindForgeCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MintSuccess.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MintSuccess,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${session.subject} • ${session.activityType} • ${fmt.format(Date(session.completedAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            text = "${session.durationMinutes}m",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanSpark,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun WeeklyActivityChart(bars: List<DailyActivityBar>) {
    val maxMins = (bars.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(15)
    val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp),
        ) {
            if (bars.isEmpty()) return@Canvas
            val slotW = size.width / bars.size
            val barW = slotW * 0.48f
            bars.forEachIndexed { idx, bar ->
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = track,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = CornerRadius(12f, 12f),
                )
                if (bar.minutes > 0) {
                    val ratio = (bar.minutes.toFloat() / maxMins.toFloat()).coerceIn(0.08f, 1f)
                    val h = size.height * ratio
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(CyanSpark, ElectricBlue, NeuralViolet)),
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(12f, 12f),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            bars.forEach { bar ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (bar.minutes > 0) "${bar.minutes}m" else "0",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bar.minutes > 0) CyanSpark else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizTrendChart(scores: List<Int>) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp),
    ) {
        // 0%, 50%, 100% guides
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val y = size.height * frac
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }

        if (scores.size == 1) {
            val y = size.height * (1f - scores[0].coerceIn(0, 100) / 100f)
            drawCircle(NeuralViolet, radius = 8f, center = Offset(size.width / 2f, y))
            return@Canvas
        }

        val stepX = size.width / (scores.size - 1).coerceAtLeast(1)
        val path = Path()
        val points = scores.mapIndexed { idx, score ->
            val x = idx * stepX
            val y = size.height * (1f - score.coerceIn(0, 100) / 100f)
            Offset(x, y)
        }
        points.forEachIndexed { idx, pt ->
            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(ElectricBlue, NeuralViolet)),
            style = Stroke(width = 6f, cap = StrokeCap.Round),
        )
        points.forEach { pt ->
            drawCircle(color = CyanSpark, radius = 7f, center = pt)
        }
    }
}
