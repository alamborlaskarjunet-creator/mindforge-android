package com.example.ui.screens.library

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.export.DocumentExporter
import com.example.data.local.GeneratedNote
import com.example.data.local.NoteCategory
import com.example.data.local.StudyMaterial
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FormattedStudyText
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.MindForgeCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch

private data class ExportRequest(
    val title: String,
    val subtitle: String,
    val body: String,
    val isPdf: Boolean,
)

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(materialId) {
        viewModel.openMaterial(materialId)
    }

    BackHandler { onBack() }

    val material by viewModel.selectedMaterial.collectAsStateWithLifecycle()
    val savedNotes by viewModel.materialNotes.collectAsStateWithLifecycle()
    val genState by viewModel.noteGenState.collectAsStateWithLifecycle()

    var showNewNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<GeneratedNote?>(null) }
    var pendingDeleteNote by remember { mutableStateOf<GeneratedNote?>(null) }
    var pendingDeleteMaterial by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ExportRequest?>(null) }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val req = pendingExport
        pendingExport = null
        if (uri != null && req != null) {
            scope.launch {
                DocumentExporter.writePdf(context, uri, req.title, req.subtitle, req.body)
                    .onSuccess {
                        Toast.makeText(context, "PDF exported successfully", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "PDF export failed", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    val createTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val req = pendingExport
        pendingExport = null
        if (uri != null && req != null) {
            scope.launch {
                DocumentExporter.writePlainText(context, uri, req.title, req.body)
                    .onSuccess {
                        Toast.makeText(context, "Text file exported successfully", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, err.localizedMessage ?: "Export failed", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    fun safeFilename(title: String, ext: String): String {
        val cleaned = title.replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').take(48)
        return "${cleaned.ifBlank { "aevyra_note" }}.$ext"
    }

    val sortedNotes = remember(savedNotes) {
        savedNotes.sortedByDescending { it.isPinned }
    }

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
                    IconButton(onClick = { viewModel.togglePinned(mat) }) {
                        Icon(
                            imageVector = if (mat.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (mat.isPinned) "Unpin material" else "Pin material",
                            tint = if (mat.isPinned) CyanSpark else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.toggleMaterialCompleted(mat) }) {
                        Icon(
                            imageVector = if (mat.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (mat.isCompleted) "Mark incomplete" else "Mark completed",
                            tint = if (mat.isCompleted) MindForgeTokens.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { pendingDeleteMaterial = true }) {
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
            // Source metadata + actions card
            item {
                MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SubjectTag(label = mat.subject)
                        SubjectTag(label = mat.sourceType, accent = NeuralViolet)
                        if (mat.folder.isNotBlank()) {
                            SubjectTag(label = mat.folder, accent = CyanSpark)
                        }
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
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = { DocumentExporter.shareText(context, mat.title, mat.textContent) },
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Share")
                        }
                        TextButton(
                            onClick = {
                                pendingExport = ExportRequest(
                                    title = mat.title,
                                    subtitle = "${mat.subject} • ${mat.sourceType}",
                                    body = mat.textContent,
                                    isPdf = true,
                                )
                                createPdfLauncher.launch(safeFilename(mat.title, "pdf"))
                            },
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Export PDF")
                        }
                        TextButton(
                            onClick = {
                                pendingExport = ExportRequest(
                                    title = mat.title,
                                    subtitle = mat.subject,
                                    body = mat.textContent,
                                    isPdf = false,
                                )
                                createTxtLauncher.launch(safeFilename(mat.title, "txt"))
                            },
                        ) {
                            Text("Export TXT")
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
                        text = "Strictly sourced from this document. Extra AI clarifications are labeled [AI Note].",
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
                item { ErrorBanner(message = genState.error!!) }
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

            // Saved Offline Notes Header + Custom Note Action
            item {
                SectionHeader(
                    title = "Saved Notes (${sortedNotes.size})",
                    actionLabel = "+ New Note",
                    onActionClick = { showNewNoteEditor = true },
                )
            }

            if (sortedNotes.isEmpty() && !genState.isGenerating) {
                item {
                    EmptyStatePanel(
                        title = "No saved notes yet",
                        subtitle = "Generate AI-grounded notes above (Summary, Detailed, Definitions, Formulas, Key Points, Revision, or Q&A Cards) or write your own custom note.",
                        icon = Icons.Rounded.NoteAdd,
                        actionLabel = "Write Custom Note",
                        onAction = { showNewNoteEditor = true },
                    )
                }
            } else {
                items(sortedNotes, key = { it.id }) { note ->
                    SavedNoteCard(
                        note = note,
                        onTogglePin = { viewModel.toggleNotePinned(note) },
                        onToggleFavorite = { viewModel.toggleNoteFavorite(note) },
                        onEdit = { editingNote = note },
                        onCopy = { DocumentExporter.copyToClipboard(context, note.title, note.content) },
                        onShare = { DocumentExporter.shareText(context, note.title, note.content) },
                        onExportPdf = {
                            pendingExport = ExportRequest(
                                title = note.title,
                                subtitle = "${mat.subject} • ${note.category}",
                                body = note.content,
                                isPdf = true,
                            )
                            createPdfLauncher.launch(safeFilename(note.title, "pdf"))
                        },
                        onExportTxt = {
                            pendingExport = ExportRequest(
                                title = note.title,
                                subtitle = mat.subject,
                                body = note.content,
                                isPdf = false,
                            )
                            createTxtLauncher.launch(safeFilename(note.title, "txt"))
                        },
                        onDelete = { pendingDeleteNote = note },
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showNewNoteEditor && material != null) {
        NoteEditorDialog(
            dialogTitle = "New Custom Note",
            initialTitle = "${material!!.title} — Note",
            initialContent = "",
            initialFolder = material!!.folder,
            initialTags = material!!.tags,
            onDismiss = { showNewNoteEditor = false },
            onSave = { title, content, folder, tags ->
                viewModel.saveCustomNote(material!!, title, content, folder, tags)
                showNewNoteEditor = false
            },
        )
    }

    editingNote?.let { note ->
        NoteEditorDialog(
            dialogTitle = "Edit Note",
            initialTitle = note.title,
            initialContent = note.content,
            initialFolder = note.folder,
            initialTags = note.tags,
            onDismiss = { editingNote = null },
            onSave = { title, content, folder, tags ->
                viewModel.updateNote(
                    note.copy(
                        title = title.ifBlank { note.title },
                        content = content,
                        folder = folder,
                        tags = tags,
                        sourceGrounded = false,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
                editingNote = null
            },
        )
    }

    pendingDeleteNote?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("Delete this note?") },
            text = { Text("Remove \"${note.title}\" permanently from your device?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteNote(note.id)
                        pendingDeleteNote = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) { Text("Cancel") }
            },
        )
    }

    if (pendingDeleteMaterial && material != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteMaterial = false },
            title = { Text("Delete study material?") },
            text = { Text("Remove \"${material!!.title}\" and all its notes from this device?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteMaterial = false
                        viewModel.deleteMaterial(material!!, onDeleted = onBack)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMaterial = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SavedNoteCard(
    note: GeneratedNote,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onExportPdf: () -> Unit,
    onExportTxt: () -> Unit,
    onDelete: () -> Unit,
) {
    val label = runCatching { NoteCategory.valueOf(note.category).label }.getOrDefault(note.category)
    MindForgeCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (note.isPinned) CyanSpark.copy(alpha = 0.55f) else MindForgeTokens.colors.cardBorder.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SubjectTag(label = label, accent = CyanSpark)
            SubjectTag(
                label = if (note.sourceGrounded) "Source-Grounded" else "Custom / Edited",
                accent = if (note.sourceGrounded) MindForgeTokens.colors.success else ElectricBlue,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                    tint = if (note.isPinned) CyanSpark else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (note.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (note.isFavorite) "Remove favorite" else "Favorite note",
                    tint = if (note.isFavorite) MindForgeTokens.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = note.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        FormattedStudyText(markdown = note.content)
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit note", modifier = Modifier.size(19.dp))
                }
            }
            item {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy note", modifier = Modifier.size(19.dp))
                }
            }
            item {
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share note", modifier = Modifier.size(19.dp))
                }
            }
            item {
                TextButton(onClick = onExportPdf) { Text("PDF") }
            }
            item {
                TextButton(onClick = onExportTxt) { Text("TXT") }
            }
            item {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete note",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    dialogTitle: String,
    initialTitle: String,
    initialContent: String,
    initialFolder: String,
    initialTags: String,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, folder: String, tags: String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var content by remember { mutableStateOf(initialContent) }
    var folder by remember { mutableStateOf(initialFolder) }
    var tags by remember { mutableStateOf(initialTags) }
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }

    fun updateContent(next: String) {
        if (next != content) {
            undoStack.add(content)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
            content = next
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(dialogTitle, style = MaterialTheme.typography.titleLarge)
                Row {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(content)
                                content = undoStack.removeAt(undoStack.lastIndex)
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(content)
                                content = redoStack.removeAt(redoStack.lastIndex)
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                }
            }
        },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Note Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("note_editor_title"),
                    )
                }
                item {
                    OutlinedTextField(
                        value = folder,
                        onValueChange = { folder = it },
                        label = { Text("Folder (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    OutlinedTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        label = { Text("Tags (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    OutlinedTextField(
                        value = content,
                        onValueChange = ::updateContent,
                        label = { Text("Note body (supports Markdown)") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth().testTag("note_editor_body"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), content.trim(), folder.trim(), tags.trim()) },
                enabled = content.isNotBlank(),
                modifier = Modifier.testTag("save_note_editor_button"),
            ) {
                Text("Save Note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
