package com.example.ui.screens.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MindForgeSubjects
import com.example.data.local.ConceptNode
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.MindForgeCard
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.KnowledgeMapViewModel
import kotlin.math.roundToInt

private fun nodeAccent(group: Int): Color = when (group % 4) {
    0 -> ElectricBlue
    1 -> NeuralViolet
    2 -> CyanSpark
    else -> MintSuccess
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeMapScreen(
    viewModel: KnowledgeMapViewModel,
    initialMapId: Long? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(initialMapId) {
        if (initialMapId != null && initialMapId > 0L) {
            viewModel.openMapById(initialMapId)
        }
    }

    val maps by viewModel.maps.collectAsStateWithLifecycle()
    val materials by viewModel.materials.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddNodeDialog by remember { mutableStateOf(false) }
    var showRelationDialogTarget by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (editor.activeMap != null) {
            viewModel.closeEditor()
        } else {
            onBack()
        }
    }

    if (editor.activeMap == null) {
        // List / Creation view
        Column(
            modifier = modifier
                .fillMaxSize()
                .testTag("knowledgemap_list_screen"),
        ) {
            TopAppBar(
                title = { Text("KnowledgeMap", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "New concept map")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (editor.error != null) {
                    item { ErrorBanner(message = editor.error!!, onDismiss = viewModel::dismissBanner) }
                }

                if (editor.isGenerating) {
                    item {
                        MindForgeCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Mapping core concepts from your study material…", color = CyanSpark)
                            }
                        }
                    }
                }

                if (materials.isNotEmpty()) {
                    item {
                        MindForgeCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = MintSuccess.copy(alpha = 0.45f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MintSuccess, modifier = Modifier.size(18.dp))
                                Text("AI-Suggest Map from Material", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Select any imported chapter to extract grounded concept nodes and links.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(materials, key = { it.id }) { mat ->
                                    FilterChip(
                                        selected = false,
                                        enabled = !editor.isGenerating,
                                        onClick = { viewModel.generateFromMaterial(mat) },
                                        label = { Text(mat.title.take(22)) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (maps.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            title = "No concept maps yet",
                            subtitle = "Create a visual map manually or let Gemini propose grounded relationships from your study materials.",
                            icon = Icons.Rounded.Hub,
                            actionLabel = "Create Blank Map",
                            onAction = { showCreateDialog = true },
                        )
                    }
                } else {
                    items(maps, key = { it.id }) { map ->
                        MindForgeCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.openMap(map) },
                            contentPadding = PaddingValues(14.dp),
                        ) {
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
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MintSuccess.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Hub, contentDescription = null, tint = MintSuccess)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = map.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        SubjectTag(label = map.subject, accent = MintSuccess)
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteMap(map.id) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete map",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Interactive Pan & Zoom Graph Editor
        var scale by remember { mutableFloatStateOf(1f) }
        var panX by remember { mutableFloatStateOf(0f) }
        var panY by remember { mutableFloatStateOf(0f) }
        val selectedNode = editor.nodes.firstOrNull { it.id == editor.selectedNodeId }
        val lineColor = MaterialTheme.colorScheme.outline

        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("knowledgemap_editor_screen"),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = editor.activeMap?.title ?: "Concept Map",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.closeEditor() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Save and close")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            scale = 1f; panX = 0f; panY = 0f
                        }) {
                            Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Reset view")
                        }
                        IconButton(onClick = { viewModel.persistCurrent() }) {
                            Icon(Icons.Rounded.Save, contentDescription = "Save locally", tint = MintSuccess)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )

                if (editor.connectSourceId != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Link mode active: tap a target node to connect",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            TextButton(onClick = viewModel::cancelConnectMode) {
                                Text("Cancel")
                            }
                        }
                    }
                }

                // Interactive Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(0.45f, 2.2f)
                                panX += pan.x
                                panY += pan.y
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // Subtle grid & edges drawn on Canvas
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f + panX
                        val cy = size.height / 2f + panY

                        // Background dot matrix for spatial orientation
                        val step = 48f * scale
                        if (step >= 18f) {
                            val startX = cx % step
                            val startY = cy % step
                            var x = startX
                            while (x < size.width) {
                                var y = startY
                                while (y < size.height) {
                                    drawCircle(
                                        color = lineColor.copy(alpha = 0.22f),
                                        radius = 1.6f,
                                        center = Offset(x, y),
                                    )
                                    y += step
                                }
                                x += step
                            }
                        }

                        // Concept edges
                        val nodeMap = editor.nodes.associateBy { it.id }
                        editor.edges.forEach { edge ->
                            val from = nodeMap[edge.fromId] ?: return@forEach
                            val to = nodeMap[edge.toId] ?: return@forEach
                            val p1 = Offset(cx + from.x * scale, cy + from.y * scale)
                            val p2 = Offset(cx + to.x * scale, cy + to.y * scale)
                            val edgeColor = nodeAccent(from.colorGroup).copy(alpha = 0.72f)
                            drawLine(
                                color = edgeColor,
                                start = p1,
                                end = p2,
                                strokeWidth = 3f * scale,
                                cap = StrokeCap.Round,
                            )
                            // Midpoint node dot
                            val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                            drawCircle(color = edgeColor, radius = 4f * scale, center = mid)
                        }
                    }

                    // Draggable Concept Nodes
                    editor.nodes.forEach { node ->
                        ConceptNodeChip(
                            node = node,
                            isSelected = editor.selectedNodeId == node.id,
                            isConnectSource = editor.connectSourceId == node.id,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (panX + node.x * scale).roundToInt(),
                                        (panY + node.y * scale).roundToInt(),
                                    )
                                }
                                .pointerInput(node.id, scale) {
                                    detectDragGestures(
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            viewModel.updateNodePosition(
                                                node.id,
                                                dragAmount.x / scale,
                                                dragAmount.y / scale,
                                            )
                                        },
                                        onDragEnd = { viewModel.persistCurrent() },
                                    )
                                },
                            onClick = {
                                if (editor.connectSourceId != null && editor.connectSourceId != node.id) {
                                    showRelationDialogTarget = node.id
                                } else {
                                    viewModel.selectNode(node.id)
                                }
                            },
                        )
                    }
                }

                // Bottom Node Inspector Panel
                if (selectedNode != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MindForgeTokens.colors.cardBorder.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = selectedNode.label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = nodeAccent(selectedNode.colorGroup),
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.startConnectMode(selectedNode.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Connect")
                                    }
                                    IconButton(onClick = { viewModel.deleteNode(selectedNode.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete node",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                            if (selectedNode.summary.isNotBlank()) {
                                Text(
                                    text = selectedNode.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val connectedLabels = editor.edges
                                .filter { it.fromId == selectedNode.id || it.toId == selectedNode.id }
                                .mapNotNull { e ->
                                    val otherId = if (e.fromId == selectedNode.id) e.toId else e.fromId
                                    val other = editor.nodes.firstOrNull { it.id == otherId }
                                    other?.let { "${e.relation} → ${it.label}" }
                                }
                            if (connectedLabels.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(connectedLabels) { rel ->
                                        SubjectTag(label = rel, accent = nodeAccent(selectedNode.colorGroup))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showAddNodeDialog = true },
                containerColor = ElectricBlue,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = if (selectedNode != null) 148.dp else 22.dp)
                    .testTag("add_concept_node_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add topic node")
            }
        }
    }

    if (showCreateDialog) {
        CreateMapDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, subject ->
                showCreateDialog = false
                viewModel.createEmptyMap(title, subject)
            },
        )
    }

    if (showAddNodeDialog) {
        AddNodeDialog(
            onDismiss = { showAddNodeDialog = false },
            onAdd = { label, summary, colorGroup ->
                showAddNodeDialog = false
                viewModel.addNode(label, summary, colorGroup)
            },
        )
    }

    showRelationDialogTarget?.let { targetId ->
        var relation by remember { mutableStateOf("relates to") }
        AlertDialog(
            onDismissRequest = {
                showRelationDialogTarget = null
                viewModel.cancelConnectMode()
            },
            title = { Text("Label Concept Relationship") },
            text = {
                OutlinedTextField(
                    value = relation,
                    onValueChange = { relation = it },
                    label = { Text("Relationship (e.g., causes, defines, uses)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.completeConnection(targetId, relation)
                    showRelationDialogTarget = null
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRelationDialogTarget = null
                    viewModel.cancelConnectMode()
                }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ConceptNodeChip(
    node: ConceptNode,
    isSelected: Boolean,
    isConnectSource: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = nodeAccent(node.colorGroup)
    Surface(
        onClick = onClick,
        modifier = modifier.widthIn(min = 96.dp, max = 148.dp),
        shape = RoundedCornerShape(14.dp),
        color = when {
            isConnectSource -> NeuralViolet.copy(alpha = 0.28f)
            isSelected -> accent.copy(alpha = 0.24f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (isSelected || isConnectSource) 2.dp else 1.2.dp,
            color = if (isConnectSource) NeuralViolet else accent,
        ),
        shadowElevation = if (isSelected) 6.dp else 2.dp,
    ) {
        Text(
            text = node.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun CreateMapDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("Physics") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New KnowledgeMap") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Chapter or Topic Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MindForgeSubjects.all) { s ->
                        FilterChip(selected = subject == s, onClick = { subject = s }, label = { Text(s) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title.ifBlank { "Concept Map" }, subject) }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AddNodeDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, Int) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(0) }
    val groupNames = listOf("Blue", "Violet", "Cyan", "Mint")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Concept Node") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Concept Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Short Note (Optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    groupNames.forEachIndexed { idx, name ->
                        FilterChip(
                            selected = group == idx,
                            onClick = { group = idx },
                            label = { Text(name) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(label, summary, group) },
                enabled = label.isNotBlank(),
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
