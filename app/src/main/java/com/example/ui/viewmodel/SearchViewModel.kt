package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SearchHistoryEntry
import com.example.data.repository.GlobalSearchResults
import com.example.data.repository.MindForgeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SearchViewModel(
    private val repository: MindForgeRepository,
) : ViewModel() {

    val recentSearches: StateFlow<List<SearchHistoryEntry>> = repository.searchHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow(GlobalSearchResults())
    val results: StateFlow<GlobalSearchResults> = _results.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var searchJob: Job? = null

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _results.value = GlobalSearchResults()
            _isSearching.value = false
            return
        }
        _isSearching.value = true
        searchJob = viewModelScope.launch {
            delay(220) // Debounce for smooth budget-device performance
            val found = repository.globalSearch(newQuery)
            _results.value = found
            _isSearching.value = false
        }
    }

    fun submitSearch(raw: String = _query.value) {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return
        _query.value = cleaned
        searchJob?.cancel()
        viewModelScope.launch {
            _isSearching.value = true
            repository.recordSearch(cleaned)
            _results.value = repository.globalSearch(cleaned)
            _isSearching.value = false
        }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }
}
