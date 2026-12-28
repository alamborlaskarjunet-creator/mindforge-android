package com.example.ui.screens.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.GeneratedNote
import com.example.data.local.NoteCategory
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FormattedStudyText
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.MindForgeCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialDetailScreen(
    materialId: Long,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onStartQuizFromMaterial: (Long) -> Unit,
    onOpenGeneratedMap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(materialId) {
        viewModel.openMaterial(materialId)
    }

    BackHandler { onBack() }

    val material by viewModel.selectedMaterial.collectAsStateWithLifecycle()
    val savedNotes by viewModel.materialNotes.collectAsStateWithLifecycle()
    val genState by viewModel.noteGenState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("material_detail_screen"),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = material?.title ?: "ForgeNotes",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                material?.let { mat ->
                    IconButton(onClick = { viewModel.toggleMaterialCompleted(mat) }) {
                        Icon(
                            imageVector = if (mat.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (mat.isCompleted) "Mark incomplete" else "Mark completed",
                            tint = if (mat.isCompleted) MindForgeTokens.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.deleteMaterial(mat, onDeleted = onBack) }) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete material",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        val mat = material
        if (mat == null) {
            EmptyStatePanel(
                title = "Material unavailable",
                subtitle = "This study material may have been deleted.",
                actionLabel = "Go Back",
                onAction = onBack,
            )
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Source metadata card
            item {
                MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SubjectTag(label = mat.subject)
                        SubjectTag(label = mat.sourceType, accent = NeuralViolet)
                        if (mat.isCompleted) {
                            SubjectTag(label = "Completed", accent = MindForgeTokens.colors.success)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = mat.textContent.take(360) + if (mat.textContent.length > 360) "…" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onStartQuizFromMaterial(mat.id) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("ForgeQuiz", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.generateMapFromMaterial(mat, onOpenGeneratedMap) },
                            enabled = !genState.isGenerating,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Build Map", maxLines = 1)
                        }
                    }
                }
            }

            // AI ForgeNotes Generator Panel
            item {
                MindForgeCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                ) {
                    Text(
                        text = "Generate Grounded ForgeNotes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Strictly sourced from this document. Gemini will not invent missing facts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(NoteCategory.entries) { cat ->
                            FilterChip(
                                selected = genState.activeCategory == cat,
                                onClick = { viewModel.selectCategory(cat) },
                                label = { Text(cat.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (genState.isGenerating) {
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
                                    text = "Synthesizing ${genState.activeCategory.label}…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CyanSpark,
                                )
                            }
                            TextButton(onClick = viewModel::cancelGeneration) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Stop")
                            }
                        }
                    } else {
                        GradientPrimaryButton(
                            text = "Generate ${genState.activeCategory.label}",
                            onClick = { viewModel.generateNote(mat, genState.activeCategory) },
                            modifier = Modifier.fillMaxWidth().testTag("generate_note_button"),
                            icon = Icons.Rounded.AutoAwesome,
                        )
                    }
                }
            }

            if (genState.error != null) {
                item {
                    ErrorBanner(message = genState.error!!)
                }
            }

            if (genState.savedBanner != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MindForgeTokens.colors.successContainer,
                        border = BorderStroke(1.dp, MindForgeTokens.colors.success.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = genState.savedBanner!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MindForgeTokens.colors.success,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            // Live streaming output
            if (genState.isGenerating && genState.streamingText.isNotEmpty()) {
                item {
                    MindForgeCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = CyanSpark.copy(alpha = 0.5f),
                    ) {
                        Text(
                            text = "LIVE GENERATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanSpark,
                        )
                        Spacer(Modifier.height(8.dp))
                        FormattedStudyText(markdown = genState.streamingText)
                    }
                }
            }

            // Saved Offline Notes
            item {
                SectionHeader(title = "Saved Notes (${savedNotes.size})")
            }

            if (savedNotes.isEmpty() && !genState.isGenerating) {
                item {
                    EmptyStatePanel(
                        title = "No saved notes yet",
                        subtitle = "Choose Summary, Detailed Notes, Definitions, Formulas, or Key Points above to generate offline-ready study notes.",
                        icon = Icons.Rounded.AutoAwesome,
                    )
                }
            } else {
                items(savedNotes, key = { it.id }) { note ->
                    SavedNoteCard(
                        note = note,
                        onDelete = { viewModel.deleteNote(note.id) },
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun SavedNoteCard(
    note: GeneratedNote,
    onDelete: () -> Unit,
) {
    val label = runCatching { NoteCategory.valueOf(note.category).label }.getOrDefault(note.category)
    MindForgeCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SubjectTag(label = label, accent = CyanSpark)
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete note",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        FormattedStudyText(markdown = note.content)
    }
}
