package com.freecamscanner.ui.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freecamscanner.domain.scan.ScanPipeline
import com.freecamscanner.vision.CropPoints
import com.freecamscanner.vision.NormPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class CaptureMode(val label: String) { SINGLE("Documento Único"), BATCH("Múltiplas Páginas") }
enum class FlashSetting { OFF, AUTO, ON }

data class LiveQuadOverlay(
    val points: List<NormPoint>,
    val frameWidth: Int,
    val frameHeight: Int,
)

data class CapturedShot(
    val file: File,
    val detectedQuad: List<NormPoint>?,
)

data class CameraUiState(
    val mode: CaptureMode = CaptureMode.SINGLE,
    val flash: FlashSetting = FlashSetting.OFF,
    val showGrid: Boolean = true,
    val liveOverlay: LiveQuadOverlay? = null,
    val captured: List<CapturedShot> = emptyList(),
    val isCapturing: Boolean = false,
    val processing: Pair<Int, Int>? = null,
    val error: String? = null,
)

sealed interface CameraEvent {
    data class SingleDone(val documentId: Long, val pageId: Long) : CameraEvent
    data class BatchDone(val documentId: Long) : CameraEvent
}

class CameraViewModel(
    private val pipeline: ScanPipeline,
    private val existingDocumentId: Long?,
) : ViewModel() {

    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()

    private val _event = MutableStateFlow<CameraEvent?>(null)
    val event: StateFlow<CameraEvent?> = _event.asStateFlow()

    private var missedFrames = 0

    fun setMode(mode: CaptureMode) = _state.update { it.copy(mode = mode) }
    fun cycleFlash() = _state.update {
        it.copy(flash = FlashSetting.entries[(it.flash.ordinal + 1) % FlashSetting.entries.size])
    }
    fun toggleGrid() = _state.update { it.copy(showGrid = !it.showGrid) }

    fun updateLiveQuad(points: List<NormPoint>?, frameWidth: Int = 0, frameHeight: Int = 0) {
        if (points != null && points.size == 4 && frameWidth > 0 && frameHeight > 0) {
            missedFrames = 0
            _state.update { current ->
                val smoothed = CropPoints.smoothCorners(current.liveOverlay?.points, points)
                current.copy(liveOverlay = LiveQuadOverlay(smoothed, frameWidth, frameHeight))
            }
        } else {
            missedFrames += 1
            if (missedFrames >= 2) {
                _state.update { it.copy(liveOverlay = null) }
            }
        }
    }

    fun setCapturing(value: Boolean) = _state.update { it.copy(isCapturing = value) }
    fun setError(message: String?) = _state.update { it.copy(error = message, isCapturing = false) }

    fun onPhotoCaptured(file: File) {
        val snapshotQuad = _state.value.liveOverlay?.points
        _state.update { it.copy(isCapturing = false, captured = it.captured + CapturedShot(file, snapshotQuad)) }
        if (_state.value.mode == CaptureMode.SINGLE) finish()
    }

    fun removeLast() {
        val last = _state.value.captured.lastOrNull() ?: return
        last.file.delete()
        _state.update { it.copy(captured = it.captured.dropLast(1)) }
    }

    fun finish() {
        val shots = _state.value.captured
        if (shots.isEmpty() || _state.value.processing != null) return
        val mode = _state.value.mode
        viewModelScope.launch {
            _state.update { it.copy(processing = 0 to shots.size) }
            try {
                // No modo único, abre direto o CropEditorScreen sem duplicar filtro pesado antes da confirmação
                val skipFilter = mode == CaptureMode.SINGLE && existingDocumentId == null
                val result = pipeline.importFiles(
                    documentId = existingDocumentId,
                    files = shots.map { it.file },
                    hintPoints = shots.map { it.detectedQuad },
                    skipInitialFilter = skipFilter,
                ) { done, total ->
                    _state.update { it.copy(processing = done to total) }
                }
                _state.update { it.copy(captured = emptyList()) }
                _event.value = if (mode == CaptureMode.SINGLE && result.pageIds.isNotEmpty()) {
                    CameraEvent.SingleDone(result.documentId, result.pageIds.first())
                } else {
                    CameraEvent.BatchDone(result.documentId)
                }
            } catch (t: Throwable) {
                _state.update { it.copy(error = "Falha ao processar: ${t.message}") }
            } finally {
                _state.update { it.copy(processing = null) }
            }
        }
    }

    fun consumeEvent() { _event.value = null }

    override fun onCleared() {
        if (_state.value.processing == null) _state.value.captured.forEach { it.file.delete() }
    }
}
