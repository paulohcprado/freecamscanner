package com.pcestari.freecamscanner.ui.crop

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pcestari.freecamscanner.data.local.PageEntity
import com.pcestari.freecamscanner.data.repository.DocumentRepository
import com.pcestari.freecamscanner.domain.scan.ScanPipeline
import com.pcestari.freecamscanner.vision.BitmapLoader
import com.pcestari.freecamscanner.vision.CropPoints
import com.pcestari.freecamscanner.vision.NormPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CropUiState(
    val page: PageEntity? = null,
    val bitmap: Bitmap? = null,
    val points: List<NormPoint> = CropPoints.fallback(),
    val isSaving: Boolean = false,
    val isDetecting: Boolean = false,
    val savedDocumentId: Long? = null,
)

class CropViewModel(
    private val pageId: Long,
    private val repository: DocumentRepository,
    private val pipeline: ScanPipeline,
) : ViewModel() {

    private val _state = MutableStateFlow(CropUiState())
    val state: StateFlow<CropUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val page = repository.getPage(pageId) ?: return@launch
            val bmp = withContext(Dispatchers.IO) { BitmapLoader.decodeFile(page.rawImagePath, 1800) }
            _state.update { it.copy(page = page, bitmap = bmp, points = CropPoints.fromJson(page.cropPointsJson)) }
        }
    }

    fun updatePoints(points: List<NormPoint>) = _state.update { it.copy(points = points) }

    fun autoDetect() {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            _state.update { it.copy(isDetecting = true) }
            val pts = pipeline.detectCorners(page)
            _state.update { it.copy(points = pts, isDetecting = false) }
        }
    }

    fun selectAll() = _state.update { it.copy(points = CropPoints.FULL) }

    fun save() {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true) }
            pipeline.reprocessPage(page.id, cropPoints = _state.value.points)
            _state.update { it.copy(isSaving = false, savedDocumentId = page.documentId) }
        }
    }

    override fun onCleared() {
        // O Bitmap é liberado pelo GC quando a UI não o referencia mais (evita recycle durante desenho).
        super.onCleared()
    }
}
