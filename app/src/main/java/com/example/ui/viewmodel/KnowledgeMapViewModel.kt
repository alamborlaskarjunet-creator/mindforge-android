package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.friendlyAiError
import com.example.data.local.ConceptEdge
import com.example.data.local.ConceptNode
import com.example.data.local.KnowledgeMap
import com.example.data.local.StudyMaterial
import com.example.data.repository.MindForgeRepository
import com.example.data.repository.decodeConceptEdges
import com.example.data.repository.decodeConceptNodes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "KnowledgeMapVM"

data class MapEditorState(
    val activeMap: KnowledgeMap? = null,
    val nodes: List<ConceptNode> = emptyList(),
    val edges: List<ConceptEdge> = emptyList(),
    val selectedNodeId: String? = null,
    val connectSourceId: String? = null,
    val isGenerating: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null,
)

class KnowledgeMapViewModel(
    private val repository: MindForgeRepository,
) : ViewModel() {

    val maps: StateFlow<List<KnowledgeMap>> = repository.allKnowledgeMaps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val materials: StateFlow<List<StudyMaterial>> = repository.allMaterials.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _editor = MutableStateFlow(MapEditorState())
    val editor: StateFlow<MapEditorState> = _editor.asStateFlow()

    private var generateJob: Job? = null

    fun openMap(map: KnowledgeMap) {
        _editor.value = MapEditorState(
            activeMap = map,
            nodes = decodeConceptNodes(map.nodesJson),
            edges = decodeConceptEdges(map.edgesJson),
        )
    }

    fun openMapById(id: Long) {
        viewModelScope.launch {
            repository.observeKnowledgeMap(id).collect { map ->
                if (map != null && _editor.value.activeMap?.id != map.id) {
                    openMap(map)
                }
            }
        }
    }

    fun closeEditor() {
        persistCurrent()
        _editor.value = MapEditorState()
    }

    fun createEmptyMap(title: String, subject: String) {
        viewModelScope.launch {
            val id = repository.createKnowledgeMap(title = title.trim(), subject = subject)
            val created = maps.value.firstOrNull { it.id == id }
            if (created != null) {
                openMap(created)
            } else {
                openMapById(id)
            }
        }
    }

    fun generateFromMaterial(material: StudyMaterial) {
        if (_editor.value.isGenerating) return
        generateJob?.cancel()
        _editor.update { it.copy(isGenerating = true, error = null, statusMessage = null) }

        generateJob = viewModelScope.launch {
            try {
                val id = repository.generateKnowledgeMapFromMaterial(material)
                _editor.update {
                    it.copy(isGenerating = false, statusMessage = "Generated map from ${material.title}")
                }
                openMapById(id)
            } catch (e: CancellationException) {
                _editor.update { it.copy(isGenerating = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI concept map generation failed", e)
                _editor.update { it.copy(isGenerating = false, error = friendlyAiError(e)) }
            }
        }
    }

    fun deleteMap(mapId: Long) {
        viewModelScope.launch {
            repository.deleteKnowledgeMap(mapId)
            if (_editor.value.activeMap?.id == mapId) {
                _editor.value = MapEditorState()
            }
        }
    }

    fun selectNode(nodeId: String?) {
        _editor.update { it.copy(selectedNodeId = nodeId) }
    }

    fun addNode(label: String, summary: String, colorGroup: Int) {
        val state = _editor.value
        val angle = (state.nodes.size * 1.1)
        val newNode = ConceptNode(
            id = "n_${UUID.randomUUID().toString().take(6)}",
            label = label.trim().take(40).ifBlank { "Concept" },
            summary = summary.trim(),
            x = (kotlin.math.cos(angle) * 200.0).toFloat(),
            y = (kotlin.math.sin(angle) * 160.0).toFloat(),
            colorGroup = colorGroup.coerceIn(0, 3),
        )
        val updatedEdges = if (state.selectedNodeId != null) {
            state.edges + ConceptEdge(state.selectedNodeId, newNode.id, "relates to")
        } else {
            state.edges
        }
        _editor.update {
            it.copy(
                nodes = it.nodes + newNode,
                edges = updatedEdges,
                selectedNodeId = newNode.id,
            )
        }
        persistCurrent()
    }

    fun updateNodePosition(nodeId: String, dx: Float, dy: Float) {
        _editor.update { state ->
            state.copy(
                nodes = state.nodes.map { n ->
                    if (n.id == nodeId) n.copy(x = n.x + dx, y = n.y + dy) else n
                }
            )
        }
    }

    fun persistCurrent() {
        val state = _editor.value
        val map = state.activeMap ?: return
        viewModelScope.launch {
            repository.saveKnowledgeMapGraph(map, state.nodes, state.edges)
        }
    }

    fun startConnectMode(fromNodeId: String) {
        _editor.update { it.copy(connectSourceId = fromNodeId, statusMessage = "Tap another node to connect") }
    }

    fun cancelConnectMode() {
        _editor.update { it.copy(connectSourceId = null, statusMessage = null) }
    }

    fun completeConnection(targetNodeId: String, relation: String) {
        val state = _editor.value
        val sourceId = state.connectSourceId ?: return
        if (sourceId == targetNodeId) {
            cancelConnectMode()
            return
        }
        val exists = state.edges.any { it.fromId == sourceId && it.toId == targetNodeId }
        val updated = if (exists) state.edges else {
            state.edges + ConceptEdge(
                fromId = sourceId,
                toId = targetNodeId,
                relation = relation.trim().ifBlank { "relates to" }.take(28),
            )
        }
        _editor.update {
            it.copy(edges = updated, connectSourceId = null, statusMessage = "Concept link saved")
        }
        persistCurrent()
    }

    fun deleteNode(nodeId: String) {
        _editor.update { state ->
            state.copy(
                nodes = state.nodes.filterNot { it.id == nodeId },
                edges = state.edges.filterNot { it.fromId == nodeId || it.toId == nodeId },
                selectedNodeId = if (state.selectedNodeId == nodeId) null else state.selectedNodeId,
                connectSourceId = if (state.connectSourceId == nodeId) null else state.connectSourceId,
            )
        }
        persistCurrent()
    }

    fun dismissBanner() {
        _editor.update { it.copy(error = null, statusMessage = null) }
    }
}
