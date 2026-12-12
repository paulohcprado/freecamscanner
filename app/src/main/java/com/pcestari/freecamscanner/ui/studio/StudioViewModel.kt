package com.pcestari.freecamscanner.ui.studio

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pcestari.freecamscanner.data.local.DocumentEntity
import com.pcestari.freecamscanner.data.local.FileStorageManager
import com.pcestari.freecamscanner.data.local.PageEntity
import com.pcestari.freecamscanner.data.repository.DocumentRepository
import com.pcestari.freecamscanner.domain.export.DocumentExporter
import com.pcestari.freecamscanner.domain.export.ExportFormat
import com.pcestari.freecamscanner.domain.export.QualityPreset
import com.pcestari.freecamscanner.domain.model.FilterType
import com.pcestari.freecamscanner.domain.scan.ScanPipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BusyState(val message: String, val done: Int = 0, val total: Int = 0)

data class ExportUiState(
    val format: ExportFormat = ExportFormat.PDF,
    val preset: QualityPreset = QualityPreset.HIGH,
    val fileName: String = "",
    val estimates: Map<QualityPreset, Long> = emptyMap(),
    val estimatesMeasured: Boolean = false,
    val isExporting: Boolean = false,
    val result: ExportOutcome? = null,
)

data class ExportOutcome(val files: List<File>, val format: ExportFormat, val totalBytes: Long, val saveToDevice: Boolean)

class StudioViewModel(
    private val documentId: Long,
    private val repository: DocumentRepository,
    private val pipeline: ScanPipeline,
    private val exporter: DocumentExporter,
    private val storage: FileStorageManager,
) : ViewModel() {

    val document: StateFlow<DocumentEntity?> = repository.observeDocument(documentId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val pages: StateFlow<List<PageEntity>> = repository.observePages(documentId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow<BusyState?>(null)
    val busy: StateFlow<BusyState?> = _busy.asStateFlow()

    private val _previews = MutableStateFlow<Map<FilterType, Bitmap>>(emptyMap())
    val previews: StateFlow<Map<FilterType, Bitmap>> = _previews.asStateFlow()
    private var previewKey: String? = null
    private var previewJob: Job? = null

    private val _export = MutableStateFlow(ExportUiState())
    val export: StateFlow<ExportUiState> = _export.asStateFlow()
    private var estimateJob: Job? = null

    /** Gera miniaturas reais dos filtros para a página atual (recorte + rotação). */
    fun loadPreviews(page: PageEntity) {
        val key = "${page.id}|${page.cropPointsJson}|${page.rotationDegrees}"
        if (key == previewKey) return
        previewKey = key
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _previews.value = runCatching { pipeline.renderFilterPreviews(page) }.getOrDefault(emptyMap())
        }
    }

    fun applyFilter(page: PageEntity, filter: FilterType) = runBusy("Aplicando ${filter.label}…") {
        pipeline.reprocessPage(page.id, filterType = filter)
    }

    fun rotate(page: PageEntity) = runBusy("Girando página…") {
        pipeline.reprocessPage(page.id, rotationDegrees = page.rotationDegrees + 90)
    }

    fun applyFilterToAll(filter: FilterType) = runBusy("Aplicando a todas as páginas…") {
        pipeline.applyFilterToAll(documentId, filter) { done, total ->
            _busy.value = BusyState("Aplicando ${filter.label} a todas as páginas…", done, total)
        }
    }

    fun deletePage(page: PageEntity) = viewModelScope.launch { repository.deletePage(page.id) }

    fun reorder(orderedIds: List<Long>) = viewModelScope.launch { repository.reorderPages(documentId, orderedIds) }

    fun importFromGallery(uris: List<Uri>) {
        if (uris.isEmpty()) return
        runBusy("Importando imagens…") {
            pipeline.importUris(documentId, uris) { done, total -> _busy.value = BusyState("Importando imagens…", done, total) }
        }
    }

    fun rename(title: String) = viewModelScope.launch { repository.renameDocument(documentId, title) }

    // ------------------------------------------------------------------ Exportação

    fun openExport() {
        val title = document.value?.title ?: "Documento"
        _export.update { it.copy(fileName = sanitize(title), result = null, isExporting = false) }
        refreshEstimates()
    }

    fun setFormat(format: ExportFormat) {
        _export.update { it.copy(format = format) }
        refreshEstimates()
    }

    fun setPreset(preset: QualityPreset) = _export.update { it.copy(preset = preset) }
    fun setFileName(name: String) = _export.update { it.copy(fileName = name) }

    private fun refreshEstimates() {
        estimateJob?.cancel()
        val format = _export.value.format
        estimateJob = viewModelScope.launch {
            val current = pages.value.ifEmpty { repository.getPages(documentId) }
            // 1) heurística instantânea
            val quick = withContext(Dispatchers.IO) {
                QualityPreset.entries.associateWith { exporter.estimate(current, it, format) }
            }
            _export.update { it.copy(estimates = quick, estimatesMeasured = false) }
            // 2) medição real por amostragem
            val measured = mutableMapOf<QualityPreset, Long>()
            for (preset in QualityPreset.entries) {
                measured[preset] = withContext(Dispatchers.Default) {
                    runCatching { exporter.measureEstimate(current, preset, format) }.getOrDefault(quick.getValue(preset))
                }
                _export.update { it.copy(estimates = quick + measured) }
            }
            _export.update { it.copy(estimatesMeasured = true) }
        }
    }

    fun runExport(saveToDevice: Boolean = false) {
        val s = _export.value
        if (s.isExporting) return
        viewModelScope.launch {
            _export.update { it.copy(isExporting = true, result = null) }
            try {
                val list = repository.getPages(documentId)
                val name = sanitize(s.fileName.ifBlank { "Documento" })
                val result = withContext(Dispatchers.IO) {
                    val dir = storage.freshExportDir()
                    when (s.format) {
                        ExportFormat.PDF -> exporter.exportToPdf(list, s.preset, File(dir, "$name.pdf"))
                        ExportFormat.IMAGES -> exporter.exportToImages(list, s.preset, dir, name)
                    }
                }
                _export.update {
                    it.copy(isExporting = false, result = ExportOutcome(result.files, s.format, result.totalBytes, saveToDevice))
                }
            } catch (t: Throwable) {
                _export.update { it.copy(isExporting = false) }
                _busy.value = null
            }
        }
    }

    fun consumeExportResult() = _export.update { it.copy(result = null) }

    private fun runBusy(message: String, block: suspend () -> Unit) {
        if (_busy.value != null) return
        viewModelScope.launch {
            _busy.value = BusyState(message)
            try {
                block()
            } finally {
                _busy.value = null
            }
        }
    }

    private fun sanitize(name: String): String =
        name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80).ifBlank { "Documento" }
}
