package com.freecamscanner.domain.scan

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.freecamscanner.data.local.FileStorageManager
import com.freecamscanner.data.local.PageEntity
import com.freecamscanner.data.repository.DocumentRepository
import com.freecamscanner.domain.model.FilterType
import com.freecamscanner.vision.BitmapLoader
import com.freecamscanner.vision.CropPoints
import com.freecamscanner.vision.DocumentEdgeDetector
import com.freecamscanner.vision.ImageProcessor
import com.freecamscanner.vision.NormPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScanPipeline(
    private val context: Context,
    private val repository: DocumentRepository,
    private val storage: FileStorageManager,
    private val detector: DocumentEdgeDetector,
    private val processor: ImageProcessor,
) {
    data class IngestResult(val documentId: Long, val pageIds: List<Long>)

    suspend fun importUris(documentId: Long?, uris: List<Uri>, onProgress: (Int, Int) -> Unit = { _, _ -> }): IngestResult =
        ingest(documentId, uris.map { uri -> { BitmapLoader.decodeUri(context, uri) } }, emptyList(), skipInitialFilter = false, onProgress = onProgress)

    suspend fun importFiles(
        documentId: Long?,
        files: List<File>,
        hintPoints: List<List<NormPoint>?> = emptyList(),
        skipInitialFilter: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): IngestResult {
        try {
            return ingest(
                documentId = documentId,
                decoders = files.map { f -> { BitmapLoader.decodeFile(f.absolutePath) } },
                hintPoints = hintPoints,
                skipInitialFilter = skipInitialFilter,
                onProgress = onProgress,
            )
        } finally {
            files.forEach { runCatching { it.delete() } }
        }
    }

    private suspend fun ingest(
        documentId: Long?,
        decoders: List<() -> Bitmap?>,
        hintPoints: List<List<NormPoint>?>,
        skipInitialFilter: Boolean,
        onProgress: (Int, Int) -> Unit,
    ): IngestResult = withContext(Dispatchers.IO) {
        val docId = documentId ?: repository.createDocument(defaultTitle())
        val ids = mutableListOf<Long>()
        val fallback = CropPoints.fallback()
        decoders.forEachIndexed { index, decode ->
            onProgress(index, decoders.size)
            val bitmap = decode() ?: return@forEachIndexed
            try {
                val files = storage.newPageFiles(docId)
                storage.saveJpeg(bitmap, files.raw, 92)
                val detected = withContext(Dispatchers.Default) { detector.detect(bitmap) }
                val hint = hintPoints.getOrNull(index)
                val points = when {
                    detected != fallback -> detected
                    hint != null && CropPoints.isValidQuad(hint) -> CropPoints.sortCorners(hint)
                    else -> detected
                }
                val filter = FilterType.DEFAULT
                if (skipInitialFilter) {
                    // Evita processar perspectiva + filtro duas vezes antes da confirmação no CropEditorScreen
                    files.raw.copyTo(files.processed, overwrite = true)
                } else {
                    val processed = withContext(Dispatchers.Default) { processor.process(bitmap, points, 0, filter) }
                    try {
                        storage.saveJpeg(processed, files.processed, 90)
                    } finally {
                        if (processed !== bitmap) processed.recycle()
                    }
                }
                ids += repository.addPage(docId, files.raw.absolutePath, files.processed.absolutePath, points, 0, filter)
            } finally {
                bitmap.recycle()
            }
        }
        onProgress(decoders.size, decoders.size)
        IngestResult(docId, ids)
    }

    suspend fun reprocessPage(
        pageId: Long,
        cropPoints: List<NormPoint>? = null,
        rotationDegrees: Int? = null,
        filterType: FilterType? = null,
    ): PageEntity? = withContext(Dispatchers.IO) {
        val page = repository.getPage(pageId) ?: return@withContext null
        val updated = page.copy(
            cropPointsJson = cropPoints?.let { CropPoints.toJson(CropPoints.sortCorners(it)) } ?: page.cropPointsJson,
            rotationDegrees = DocumentRepository.normalizeRotation(rotationDegrees ?: page.rotationDegrees),
            filterType = filterType?.name ?: page.filterType,
        )
        renderPage(updated)
        repository.updatePage(updated)
        updated
    }

    suspend fun applyFilterToAll(documentId: Long, filterType: FilterType, onProgress: (Int, Int) -> Unit = { _, _ -> }) =
        withContext(Dispatchers.Default) {
            val pages = repository.getPages(documentId)
            pages.forEachIndexed { index, page ->
                onProgress(index, pages.size)
                val updated = page.copy(filterType = filterType.name)
                renderPage(updated)
                repository.updatePage(updated)
            }
            onProgress(pages.size, pages.size)
        }

    suspend fun renderFilterPreviews(page: PageEntity, maxSide: Int = 220): Map<FilterType, Bitmap> =
        withContext(Dispatchers.Default) {
            val raw = BitmapLoader.decodeFile(page.rawImagePath, maxSide * 3) ?: return@withContext emptyMap()
            try {
                val warped = processor.applyPerspectiveTransform(raw, CropPoints.fromJson(page.cropPointsJson), page.rotationDegrees)
                val small = BitmapLoader.scaleToMax(warped, maxSide)
                try {
                    FilterType.entries.associateWith { f ->
                        val out = processor.applyFilter(small, f)
                        if (out === small) small.copy(Bitmap.Config.ARGB_8888, false) else out
                    }
                } finally {
                    small.recycle()
                }
            } finally {
                raw.recycle()
            }
        }

    private suspend fun renderPage(page: PageEntity) = withContext(Dispatchers.Default) {
        val raw = BitmapLoader.decodeFile(page.rawImagePath) ?: return@withContext
        try {
            val out = processor.process(
                raw,
                CropPoints.fromJson(page.cropPointsJson),
                page.rotationDegrees,
                FilterType.fromName(page.filterType),
            )
            try {
                storage.saveJpeg(out, File(page.processedImagePath), 90)
            } finally {
                if (out !== raw) out.recycle()
            }
        } finally {
            raw.recycle()
        }
    }

    suspend fun detectCorners(page: PageEntity): List<NormPoint> = withContext(Dispatchers.Default) {
        val bmp = BitmapLoader.decodeFile(page.rawImagePath, 1200) ?: return@withContext CropPoints.fallback()
        try { detector.detect(bmp) } finally { bmp.recycle() }
    }

    private fun defaultTitle(): String =
        "Scan " + SimpleDateFormat("dd-MM-yyyy HH.mm", Locale("pt", "BR")).format(Date())
}
