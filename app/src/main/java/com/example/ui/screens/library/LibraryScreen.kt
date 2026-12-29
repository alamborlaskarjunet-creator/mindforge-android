package com.example.ui.screens.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MindForgeSubjects
import com.example.R
import com.example.data.export.DocumentExporter
import com.example.data.local.MaterialSourceType
import com.example.data.local.SortOrder
import com.example.data.local.StudyMaterial
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MindForgeCard
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.LibraryViewModel

private enum class LibraryScopeFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    FAVORITES("Favorites"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenMaterial: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val materials by viewModel.allMaterials.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val importMessage by viewModel.importMessage.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedScope by remember { mutableStateOf(LibraryScopeFilter.ALL) }
    var selectedSubject by remember { mutableStateOf("All") }
    var selectedFolder by remember { mutableStateOf("All") }
    var sortOrder by remember { mutableStateOf(SortOrder.NEWEST) }
    var importSubject by remember { mutableStateOf("Physics") }

    var showAddTextDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var pendingRename by remember { mutableStateOf<StudyMaterial?>(null) }
    var pendingOrganize by remember { mutableStateOf<StudyMaterial?>(null) }
    var pendingDelete by remember { mutableStateOf<StudyMaterial?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFile(uri, importSubject) { createdId ->
                onOpenMaterial(createdId)
            }
        }
    }

    val folderNames = remember(folders, materials) {
        (folders.map { it.name } + materials.map { it.folder }.filter { it.isNotBlank() })
            .distinct()
            .sorted()
    }

    val filtered = remember(materials, searchQuery, selectedScope, selectedSubject, selectedFolder, sortOrder) {
        val q = searchQuery.trim().lowercase()
        val matched = materials.filter { mat ->
            val scopeOk = when (selectedScope) {
                LibraryScopeFilter.ALL -> true
                LibraryScopeFilter.PINNED -> mat.isPinned
                LibraryScopeFilter.FAVORITES -> mat.isFavorite
            }
            val subjectOk = selectedSubject == "All" || mat.subject == selectedSubject
            val folderOk = selectedFolder == "All" || mat.folder == selectedFolder
            val queryOk = q.isEmpty() ||
                mat.title.lowercase().contains(q) ||
                mat.subject.lowercase().contains(q) ||
                mat.folder.lowercase().contains(q) ||
                mat.tags.lowercase().contains(q) ||
                mat.textContent.lowercase().contains(q)
            scopeOk && subjectOk && folderOk && queryOk
        }

        val sorted = when (sortOrder) {
            SortOrder.NEWEST -> matched.sortedByDescending { it.lastOpenedAt }
            SortOrder.OLDEST -> matched.sortedBy { it.createdAt }
            SortOrder.ALPHABETICAL -> matched.sortedBy { it.title.lowercase() }
        }
        // Keep pinned items first while preserving chosen sort order within groups
        sorted.sortedByDescending { it.isPinned }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ForgeNotes Library",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Stored privately on device until you run an AI action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { showNewFolderDialog = true },
                    modifier = Modifier.testTag("create_folder_button"),
                ) {
                    Icon(
                        Icons.Rounded.CreateNewFolder,
                        contentDescription = "Create folder",
                        tint = CyanSpark,
                    )
                }
            }

            // Local Search Bar with Paste & Clear
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter by title, subject, folder, or tag…") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Clear filter")
                        }
                    } else {
                        IconButton(onClick = {
                            DocumentExporter.readFromClipboard(context)?.let { searchQuery = it }
                        }) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste search text")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input"),
            )

            // Import & Add Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        filePicker.launch(arrayOf("application/pdf", "text/plain", "text/markdown", "text/*"))
                    },
                    enabled = !isImporting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_document_button"),
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Import PDF / TXT", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { showAddTextDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_text_material_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Paste Text")
                }
            }

            if (importMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = importMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearImportMessage) {
                            Text("OK")
                        }
                    }
                }
            }

            // Scope + Sort row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryScopeFilter.entries) { scope ->
                    FilterChip(
                        selected = selectedScope == scope,
                        onClick = { selectedScope = scope },
                        label = { Text(scope.label) },
                    )
                }
                items(SortOrder.entries) { order ->
                    FilterChip(
                        selected = sortOrder == order,
                        onClick = { sortOrder = order },
                        label = { Text("Sort: ${order.label}") },
                    )
                }
            }

            // Subject + Folder Filter Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All") + MindForgeSubjects.all) { subj ->
                    FilterChip(
                        selected = selectedSubject == subj && selectedFolder == "All",
                        onClick = {
                            selectedSubject = subj
                            selectedFolder = "All"
                            if (subj != "All") importSubject = subj
                        },
                        label = { Text(subj) },
                    )
                }
                items(folderNames) { folderName ->
                    FilterChip(
                        selected = selectedFolder == folderName,
                        onClick = {
                            selectedFolder = if (selectedFolder == folderName) "All" else folderName
                            selectedSubject = "All"
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(folderName) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyStatePanel(
                    title = if (materials.isEmpty()) "No study materials yet" else "No matching materials",
                    subtitle = if (materials.isEmpty()) {
                        "Upload a PDF chapter, import a .txt / .md file, or paste your lecture text to build grounded notes and quizzes."
                    } else {
                        "Try clearing your search filter, folder, or pinned/favorite scope."
                    },
                    illustrationRes = R.drawable.img_empty_library,
                    actionLabel = if (materials.isEmpty()) "Add Text Material" else "Clear Filters",
                    onAction = {
                        if (materials.isEmpty()) {
                            showAddTextDialog = true
                        } else {
                            searchQuery = ""
                            selectedScope = LibraryScopeFilter.ALL
                            selectedSubject = "All"
                            selectedFolder = "All"
                        }
                    },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { mat ->
                    LibraryMaterialCard(
                        material = mat,
                        onOpen = { onOpenMaterial(mat.id) },
                        onTogglePin = { viewModel.togglePinned(mat) },
                        onToggleFavorite = { viewModel.toggleFavorite(mat) },
                        onRename = { pendingRename = mat },
                        onOrganize = { pendingOrganize = mat },
                        onDelete = { pendingDelete = mat },
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showAddTextDialog) {
        AddTextMaterialDialog(
            defaultSubject = if (selectedSubject == "All") importSubject else selectedSubject,
            defaultFolder = if (selectedFolder == "All") "" else selectedFolder,
            existingFolders = folderNames,
            onDismiss = { showAddTextDialog = false },
            onSave = { title, subject, content, folder, tags ->
                showAddTextDialog = false
                if (folder.isNotBlank()) viewModel.createFolder(folder)
                viewModel.addManualText(title, subject, content, folder, tags) { id ->
                    onOpenMaterial(id)
                }
            },
        )
    }

    if (showNewFolderDialog) {
        NewFolderDialog(
            onDismiss = { showNewFolderDialog = false },
            onCreate = { name ->
                viewModel.createFolder(name)
                showNewFolderDialog = false
            },
        )
    }

    pendingRename?.let { target ->
        RenameMaterialDialog(
            currentTitle = target.title,
            onDismiss = { pendingRename = null },
            onSave = { newTitle ->
                viewModel.renameMaterial(target.id, newTitle)
                pendingRename = null
            },
        )
    }

    pendingOrganize?.let { target ->
        OrganizeMaterialDialog(
            material = target,
            existingFolders = folderNames,
            onDismiss = { pendingOrganize = null },
            onSave = { folder, tags ->
                if (folder.isNotBlank()) viewModel.createFolder(folder)
                viewModel.updateOrganization(target.id, folder, tags)
                pendingOrganize = null
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete study material?") },
            text = {
                Text("This removes \"${target.title}\", its local file copy, and all generated ForgeNotes from your device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMaterial(target)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun LibraryMaterialCard(
    material: StudyMaterial,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onOrganize: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val icon = when (material.sourceType) {
        MaterialSourceType.PDF.name -> Icons.Rounded.Description
        MaterialSourceType.FILE.name -> Icons.Rounded.MenuBook
        else -> Icons.Rounded.EditNote
    }
    val accent = when (material.sourceType) {
        MaterialSourceType.PDF.name -> NeuralViolet
        MaterialSourceType.FILE.name -> CyanSpark
        else -> ElectricBlue
    }
    MindForgeCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("material_card_${material.id}"),
        onClick = onOpen,
        borderColor = if (material.isPinned) CyanSpark.copy(alpha = 0.55f) else MindForgeTokens.colors.cardBorder.copy(alpha = 0.65f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SubjectTag(label = material.subject, accent = accent)
                    if (material.folder.isNotBlank()) {
                        SubjectTag(label = material.folder, accent = NeuralViolet)
                    }
                    if (material.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = CyanSpark,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (material.isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favorite",
                            tint = MindForgeTokens.colors.warning,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (material.isCompleted) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Completed",
                            tint = MindForgeTokens.colors.success,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Text(
                    text = material.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = when (material.sourceType) {
                    MaterialSourceType.PDF.name -> "PDF • ${material.pageCount} pages"
                    else -> "${material.sourceType} • ${material.characterCount} chars"
                }
                val tagsSuffix = if (material.tags.isNotBlank()) " • #${material.tags.split(",").first().trim()}" else ""
                Text(
                    text = meta + tagsSuffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("material_menu_${material.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More actions for ${material.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (material.isPinned) "Unpin" else "Pin to top") },
                        leadingIcon = {
                            Icon(
                                if (material.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = null,
                            )
                        },
                        onClick = { menuExpanded = false; onTogglePin() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (material.isFavorite) "Remove favorite" else "Add to favorites") },
                        leadingIcon = {
                            Icon(
                                if (material.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                            )
                        },
                        onClick = { menuExpanded = false; onToggleFavorite() },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
                        onClick = { menuExpanded = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Folder & tags") },
                        leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                        onClick = { menuExpanded = false; onOrganize() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { menuExpanded = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddTextMaterialDialog(
    defaultSubject: String,
    defaultFolder: String,
    existingFolders: List<String>,
    onDismiss: () -> Unit,
    onSave: (title: String, subject: String, content: String, folder: String, tags: String) -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf(defaultSubject) }
    var content by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(defaultFolder) }
    var tags by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Study Material") },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Chapter or Note Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manual_title_input"),
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MindForgeSubjects.all) { s ->
                            FilterChip(
                                selected = subject == s,
                                onClick = { subject = s },
                                label = { Text(s) },
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = folder,
                        onValueChange = { folder = it },
                        label = { Text("Folder (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (existingFolders.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(existingFolders) { f ->
                                FilterChip(
                                    selected = folder == f,
                                    onClick = { folder = f },
                                    label = { Text(f) },
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        label = { Text("Tags (comma-separated, optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Content", style = MaterialTheme.typography.labelLarge)
                        Row {
                            TextButton(onClick = {
                                DocumentExporter.readFromClipboard(context)?.let { pasted ->
                                    content = if (content.isBlank()) pasted else "$content\n$pasted"
                                }
                            }) {
                                Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Paste")
                            }
                            if (content.isNotEmpty()) {
                                TextButton(onClick = { content = "" }) { Text("Clear") }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Paste lecture notes, textbook text, or summary") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("manual_content_input"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, subject, content, folder.trim(), tags.trim()) },
                enabled = content.isNotBlank(),
                modifier = Modifier.testTag("save_manual_material_button"),
            ) {
                Text("Save Locally")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun NewFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("new_folder_name_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim()) },
                enabled = name.isNotBlank(),
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun RenameMaterialDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var title by remember { mutableStateOf(currentTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Material") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("rename_material_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim()) },
                enabled = title.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun OrganizeMaterialDialog(
    material: StudyMaterial,
    existingFolders: List<String>,
    onDismiss: () -> Unit,
    onSave: (folder: String, tags: String) -> Unit,
) {
    var folder by remember { mutableStateOf(material.folder) }
    var tags by remember { mutableStateOf(material.tags) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Folder & Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = folder,
                    onValueChange = { folder = it },
                    label = { Text("Folder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existingFolders.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existingFolders) { f ->
                            FilterChip(
                                selected = folder == f,
                                onClick = { folder = f },
                                label = { Text(f) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(folder.trim(), tags.trim()) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
