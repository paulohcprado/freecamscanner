package com.pcestari.freecamscanner.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pcestari.freecamscanner.data.local.DocumentSummary
import com.pcestari.freecamscanner.data.repository.DocumentRepository
import com.pcestari.freecamscanner.domain.scan.ScanPipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val documents: List<DocumentSummary> = emptyList(),
    val query: String = "",
    val isLoaded: Boolean = false,
    val importProgress: Pair<Int, Int>? = null,
)

class HomeViewModel(
    private val repository: DocumentRepository,
    private val pipeline: ScanPipeline,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val importProgress = MutableStateFlow<Pair<Int, Int>?>(null)

    val state: StateFlow<HomeUiState> = combine(repository.observeDocuments(), query, importProgress) { docs, q, progress ->
        val filtered = if (q.isBlank()) docs else docs.filter { it.document.title.contains(q.trim(), ignoreCase = true) }
        HomeUiState(filtered, q, true, progress)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private val _openDocument = MutableStateFlow<Long?>(null)
    val openDocument: StateFlow<Long?> = _openDocument.asStateFlow()

    fun onQueryChange(value: String) = query.update { value }

    fun rename(id: Long, title: String) = viewModelScope.launch { repository.renameDocument(id, title) }

    fun delete(id: Long) = viewModelScope.launch { repository.deleteDocument(id) }

    fun importFromGallery(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importProgress.value = 0 to uris.size
            try {
                val result = pipeline.importUris(null, uris) { done, total -> importProgress.value = done to total }
                if (result.pageIds.isNotEmpty()) _openDocument.value = result.documentId
            } finally {
                importProgress.value = null
            }
        }
    }

    fun consumeOpenDocument() { _openDocument.value = null }
}
