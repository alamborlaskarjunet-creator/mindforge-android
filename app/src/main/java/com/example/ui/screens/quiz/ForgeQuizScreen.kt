package com.example.ui.screens.quiz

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MindForgeSubjects
import com.example.data.export.DocumentExporter
import com.example.data.local.QuizDifficulty
import com.example.data.repository.decodeStringList
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.MindForgeCard
import com.example.ui.components.ProgressRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.QuizPhase
import com.example.ui.viewmodel.QuizViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgeQuizScreen(
    viewModel: QuizViewModel,
    initialMaterialId: Long? = null,
    initialPhase: QuizPhase = QuizPhase.SETUP,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    LaunchedEffect(initialMaterialId, initialPhase) {
        if (initialMaterialId != null && initialMaterialId > 0L) {
            viewModel.selectMaterialById(initialMaterialId)
        } else if (initialPhase == QuizPhase.HISTORY) {
            viewModel.setPhase(QuizPhase.HISTORY)
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val materials by viewModel.materials.collectAsStateWithLifecycle()
    val savedQuizzes by viewModel.savedQuizzes.collectAsStateWithLifecycle()
    val attempts by viewModel.attempts.collectAsStateWithLifecycle()

    BackHandler {
        if (state.phase != QuizPhase.SETUP) {
            viewModel.setPhase(QuizPhase.SETUP)
        } else {
            onBack()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("forgequiz_screen"),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = when (state.phase) {
                        QuizPhase.SETUP -> "ForgeQuiz"
                        QuizPhase.ACTIVE -> state.active?.quiz?.title ?: "Active Quiz"
                        QuizPhase.RESULTS -> "Quiz Results"
                        QuizPhase.HISTORY -> "Quiz History"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = {
                        if (state.phase != QuizPhase.SETUP) viewModel.setPhase(QuizPhase.SETUP) else onBack()
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (state.phase == QuizPhase.SETUP) {
                    IconButton(onClick = { viewModel.setPhase(QuizPhase.HISTORY) }) {
                        Icon(Icons.Rounded.History, contentDescription = "Quiz history")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        when (state.phase) {
            QuizPhase.SETUP -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        MindForgeCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeuralViolet.copy(alpha = 0.45f),
                        ) {
                            Text(
                                text = "Configure Practice Quiz",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Answers and explanations stay hidden until you submit each response.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Spacer(Modifier.height(14.dp))
                            Text("Source Material (Optional)", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = state.selectedMaterialId == null,
                                        onClick = { viewModel.selectMaterial(null) },
                                        label = { Text("General Topic") },
                                    )
                                }
                                items(materials, key = { it.id }) { mat ->
                                    FilterChip(
                                        selected = state.selectedMaterialId == mat.id,
                                        onClick = { viewModel.selectMaterial(mat) },
                                        label = { Text(mat.title.take(22)) },
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Text("Subject", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(MindForgeSubjects.all) { subj ->
                                    FilterChip(
                                        selected = state.subject == subj,
                                        onClick = { viewModel.setSubject(subj) },
                                        label = { Text(subj) },
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Text("Difficulty", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuizDifficulty.entries.forEach { diff ->
                                    FilterChip(
                                        selected = state.difficulty == diff,
                                        onClick = { viewModel.setDifficulty(diff) },
                                        label = { Text(diff.label) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Text("Question Formats", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.includeMcq,
                                    onClick = viewModel::toggleMcq,
                                    label = { Text("Multiple Choice") },
                                    modifier = Modifier.weight(1f),
                                )
                                FilterChip(
                                    selected = state.includeTrueFalse,
                                    onClick = viewModel::toggleTf,
                                    label = { Text("True / False") },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Questions", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "${state.questionCount}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanSpark,
                                )
                            }
                            Slider(
                                value = state.questionCount.toFloat(),
                                onValueChange = { viewModel.setQuestionCount(it.toInt()) },
                                valueRange = 3f..10f,
                                steps = 6,
                            )

                            Spacer(Modifier.height(10.dp))
                            if (state.isGenerating) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = "Generating ${state.questionCount} questions…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CyanSpark,
                                        )
                                    }
                                    TextButton(onClick = viewModel::cancelGeneration) {
                                        Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Cancel")
                                    }
                                }
                            } else {
                                GradientPrimaryButton(
                                    text = "Generate ForgeQuiz",
                                    onClick = viewModel::generateQuiz,
                                    modifier = Modifier.fillMaxWidth().testTag("generate_quiz_button"),
                                    icon = Icons.Rounded.AutoAwesome,
                                )
                            }
                        }
                    }

                    if (state.error != null) {
                        item { ErrorBanner(message = state.error!!) }
                    }

                    if (savedQuizzes.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Saved Quizzes (${savedQuizzes.size})",
                                actionLabel = "History",
                                onActionClick = { viewModel.setPhase(QuizPhase.HISTORY) },
                            )
                        }
                        items(savedQuizzes, key = { it.id }) { quiz ->
                            MindForgeCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        SubjectTag(label = "${quiz.subject} • ${quiz.difficulty}", accent = NeuralViolet)
                                        Text(
                                            text = quiz.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${quiz.questionCount} questions • Offline ready",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { viewModel.retakeSavedQuiz(quiz.id) }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Start quiz", tint = ElectricBlue)
                                        }
                                        IconButton(onClick = { viewModel.deleteSavedQuiz(quiz.id) }) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete quiz",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(18.dp)) }
                }
            }

            QuizPhase.ACTIVE -> {
                val active = state.active ?: return
                val question = active.questions[active.currentIndex]
                val options = remember(question.id) { decodeStringList(question.optionsJson) }
                val progress = (active.currentIndex + 1).toFloat() / active.questions.size.toFloat()

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Question ${active.currentIndex + 1} of ${active.questions.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = CyanSpark,
                            )
                            SubjectTag(label = question.topicTag, accent = NeuralViolet)
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                        )
                    }

                    item {
                        MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = question.questionText,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        val formatted = buildString {
                                            appendLine(question.questionText)
                                            options.forEachIndexed { i, opt -> appendLine("${'A' + i}. $opt") }
                                        }
                                        DocumentExporter.copyToClipboard(context, "Quiz Question", formatted)
                                    },
                                ) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy question",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    items(options.indices.toList()) { idx ->
                        val isSelected = active.selectedOption == idx
                        val isCorrect = idx == question.correctIndex
                        // Only reveal correct/incorrect colors AFTER submission!
                        val borderColor = when {
                            !active.isSubmitted && isSelected -> ElectricBlue
                            active.isSubmitted && isCorrect -> MindForgeTokens.colors.success
                            active.isSubmitted && isSelected && !isCorrect -> MaterialTheme.colorScheme.error
                            else -> MindForgeTokens.colors.cardBorder.copy(alpha = 0.65f)
                        }
                        val bgColor = when {
                            !active.isSubmitted && isSelected -> ElectricBlue.copy(alpha = 0.14f)
                            active.isSubmitted && isCorrect -> MindForgeTokens.colors.successContainer
                            active.isSubmitted && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !active.isSubmitted) { viewModel.selectOption(idx) }
                                .testTag("quiz_option_$idx"),
                            shape = RoundedCornerShape(16.dp),
                            color = bgColor,
                            border = BorderStroke(1.5.dp, borderColor),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "${('A' + idx)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = borderColor,
                                )
                                Text(
                                    text = options[idx],
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (active.isSubmitted && isCorrect) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Correct answer",
                                        tint = MindForgeTokens.colors.success,
                                    )
                                } else if (active.isSubmitted && isSelected && !isCorrect) {
                                    Icon(
                                        Icons.Rounded.Cancel,
                                        contentDescription = "Incorrect answer",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }

                    if (active.isSubmitted) {
                        item {
                            val wasRight = active.selectedOption == question.correctIndex
                            MindForgeCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = if (wasRight) {
                                    MindForgeTokens.colors.successContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                                borderColor = if (wasRight) {
                                    MindForgeTokens.colors.success.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (wasRight) "Correct!" else "Not quite — Explanation",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (wasRight) MindForgeTokens.colors.success else MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    IconButton(
                                        onClick = {
                                            DocumentExporter.copyToClipboard(context, "Quiz Explanation", question.explanation)
                                        },
                                    ) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = "Copy explanation",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = question.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        if (!active.isSubmitted) {
                            GradientPrimaryButton(
                                text = "Submit Answer",
                                onClick = viewModel::submitAnswer,
                                enabled = active.selectedOption != null,
                                modifier = Modifier.fillMaxWidth().testTag("submit_answer_button"),
                                icon = Icons.Rounded.CheckCircle,
                            )
                        } else {
                            Button(
                                onClick = viewModel::nextQuestionOrFinish,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("next_question_button"),
                            ) {
                                Text(
                                    if (active.currentIndex < active.questions.lastIndex) "Next Question" else "Finish & Save Score"
                                )
                            }
                        }
                    }
                }
            }

            QuizPhase.RESULTS -> {
                val active = state.active ?: return
                val total = active.questions.size
                val percent = if (total > 0) (active.correctCount * 100) / total else 0
                val incorrectItems = remember(active) {
                    active.questions.mapIndexedNotNull { idx, q ->
                        val chosen = active.userAnswers[idx]
                        if (chosen != null && chosen != q.correctIndex) Triple(idx, q, chosen) else null
                    }
                }
                val shareSummary = remember(active) {
                    buildString {
                        appendLine("Quiz: ${active.quiz.title} (${active.quiz.subject} • ${active.quiz.difficulty})")
                        appendLine("Score: ${active.correctCount}/$total ($percent%)")
                        if (active.weakTopics.isNotEmpty()) {
                            appendLine("Topics to revise: ${active.weakTopics.distinct().joinToString(", ")}")
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFF0E152B))
                                .padding(horizontal = 36.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ProgressRing(
                                    progress = percent / 100f,
                                    size = 132.dp,
                                    strokeWidth = 12.dp,
                                    centerLabel = "$percent%",
                                    centerCaption = "${active.correctCount}/$total",
                                )
                                Text(
                                    text = when {
                                        percent >= 80 -> "Strong mastery!"
                                        percent >= 50 -> "Solid progress!"
                                        else -> "Worth revising"
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    if (active.weakTopics.isNotEmpty()) {
                        item {
                            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Topics to Revise", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(active.weakTopics.distinct()) { topic ->
                                        SubjectTag(label = topic, accent = MindForgeTokens.colors.warning)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { DocumentExporter.shareText(context, "Aevyra Quiz Result", shareSummary) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Share")
                            }
                            OutlinedButton(
                                onClick = viewModel::retakeActiveQuiz,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("retry_quiz_button"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Retry Quiz")
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.setPhase(QuizPhase.HISTORY) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("View History")
                            }
                            Button(
                                onClick = { viewModel.setPhase(QuizPhase.SETUP) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("New Quiz")
                            }
                        }
                    }

                    if (incorrectItems.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Review Incorrect Answers (${incorrectItems.size})")
                        }
                        items(incorrectItems, key = { it.second.id }) { (idx, q, chosenIdx) ->
                            val opts = remember(q.id) { decodeStringList(q.optionsJson) }
                            val chosenText = opts.getOrElse(chosenIdx) { "Option ${chosenIdx + 1}" }
                            val correctText = opts.getOrElse(q.correctIndex) { "Option ${q.correctIndex + 1}" }
                            MindForgeCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                            ) {
                                SubjectTag(label = "Q${idx + 1} • ${q.topicTag}", accent = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.height(6.dp))
                                Text(q.questionText, style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Your answer: $chosenText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = "Correct answer: $correctText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MindForgeTokens.colors.success,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = q.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            QuizPhase.HISTORY -> {
                val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                if (attempts.isEmpty()) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        EmptyStatePanel(
                            title = "No quiz attempts yet",
                            subtitle = "Complete your first ForgeQuiz to track scores and identify topics requiring revision.",
                            icon = Icons.Rounded.Quiz,
                            actionLabel = "Create Quiz",
                            onAction = { viewModel.setPhase(QuizPhase.SETUP) },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(attempts, key = { it.id }) { attempt ->
                            MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = attempt.quizTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${attempt.subject} • ${attempt.difficulty} • ${fmt.format(Date(attempt.completedAt))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (attempt.scorePercent >= 70) {
                                            MindForgeTokens.colors.successContainer
                                        } else {
                                            MindForgeTokens.colors.warningContainer
                                        },
                                    ) {
                                        Text(
                                            text = "${attempt.scorePercent}%",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (attempt.scorePercent >= 70) {
                                                MindForgeTokens.colors.success
                                            } else {
                                                MindForgeTokens.colors.warning
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
