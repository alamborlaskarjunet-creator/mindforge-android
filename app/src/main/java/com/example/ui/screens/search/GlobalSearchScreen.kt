package com.example.ui.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.DocumentExporter
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.HighlightedText
import com.example.ui.components.MindForgeCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.SearchViewModel

private val SEARCH_SUGGESTIONS = listOf("Physics", "Formulas", "Summary", "Newton", "Definitions", "Quiz")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onOpenMaterial: (Long) -> Unit,
    onOpenTutor: () -> Unit,
    onOpenQuizHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()

    BackHandler { onBack() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("global_search_screen"),
    ) {
        TopAppBar(
            title = { Text("Search Aevyra", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        OutlinedTextField(
            value = query,
            onValueChange = viewModel::onQueryChange,
            placeholder = { Text("Search notes, materials, quizzes, chats, tags…") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                    }
                } else {
                    IconButton(onClick = {
                        val pasted = DocumentExporter.readFromClipboard(context)
                        if (pasted != null) viewModel.submitSearch(pasted)
                    }) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste query")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("global_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        if (query.isBlank()) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text("Quick Suggestions", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SEARCH_SUGGESTIONS) { chip ->
                            AssistChip(
                                onClick = { viewModel.submitSearch(chip) },
                                label = { Text(chip) },
                            )
                        }
                    }
                }

                if (recent.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Recent Searches", style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = viewModel::clearHistory) {
                                Text("Clear")
                            }
                        }
                    }
                    items(recent, key = { it.query }) { entry ->
                        MindForgeCard(
                            onClick = { viewModel.submitSearch(entry.query) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Text(entry.query, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        } else if (isSearching) {
            Row(
                modifier = Modifier.padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Searching local library…", style = MaterialTheme.typography.bodyMedium)
            }
        } else if (results.totalCount == 0) {
            EmptyStatePanel(
                title = "No matching results",
                subtitle = "No saved materials, notes, quiz history, or AI Tutor messages match \"$query\".",
                icon = Icons.Rounded.Search,
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (results.materials.isNotEmpty()) {
                    item { SectionHeader(title = "Study Materials (${results.materials.size})") }
                    items(results.materials, key = { "m_${it.id}" }) { mat ->
                        MindForgeCard(onClick = {
                            viewModel.submitSearch(query)
                            onOpenMaterial(mat.id)
                        }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SubjectTag(label = mat.subject, accent = ElectricBlue)
                                if (mat.folder.isNotBlank()) SubjectTag(label = mat.folder, accent = NeuralViolet)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(mat.title, style = MaterialTheme.typography.titleMedium)
                            HighlightedText(text = mat.textContent.take(180), query = query)
                        }
                    }
                }

                if (results.notes.isNotEmpty()) {
                    item { SectionHeader(title = "ForgeNotes (${results.notes.size})") }
                    items(results.notes, key = { "n_${it.id}" }) { note ->
                        MindForgeCard(onClick = {
                            viewModel.submitSearch(query)
                            onOpenMaterial(note.materialId)
                        }) {
                            SubjectTag(label = note.category, accent = CyanSpark)
                            Spacer(Modifier.height(4.dp))
                            Text(note.title, style = MaterialTheme.typography.titleMedium)
                            HighlightedText(text = note.content.take(180), query = query)
                        }
                    }
                }

                if (results.attempts.isNotEmpty()) {
                    item { SectionHeader(title = "Quiz History (${results.attempts.size})") }
                    items(results.attempts, key = { "q_${it.id}" }) { attempt ->
                        MindForgeCard(onClick = {
                            viewModel.submitSearch(query)
                            onOpenQuizHistory()
                        }) {
                            SubjectTag(label = "${attempt.subject} • ${attempt.scorePercent}%", accent = NeuralViolet)
                            Spacer(Modifier.height(4.dp))
                            HighlightedText(text = attempt.quizTitle, query = query, maxLines = 1)
                        }
                    }
                }

                if (results.tutorMessages.isNotEmpty()) {
                    item { SectionHeader(title = "AI Tutor History (${results.tutorMessages.size})") }
                    items(results.tutorMessages, key = { "t_${it.id}" }) { msg ->
                        MindForgeCard(onClick = {
                            viewModel.submitSearch(query)
                            onOpenTutor()
                        }) {
                            SubjectTag(label = "${msg.subject} • ${msg.role}", accent = ElectricBlue)
                            Spacer(Modifier.height(4.dp))
                            HighlightedText(text = msg.content.take(180), query = query)
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
