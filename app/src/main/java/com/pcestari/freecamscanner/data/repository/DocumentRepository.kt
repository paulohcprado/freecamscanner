package com.pcestari.freecamscanner.data.repository

import com.pcestari.freecamscanner.data.local.DocumentDao
import com.pcestari.freecamscanner.data.local.DocumentEntity
import com.pcestari.freecamscanner.data.local.DocumentSummary
import com.pcestari.freecamscanner.data.local.FileStorageManager
import com.pcestari.freecamscanner.data.local.PageEntity
import com.pcestari.freecamscanner.data.local.TransactionRunner
import com.pcestari.freecamscanner.domain.model.FilterType
import com.pcestari.freecamscanner.vision.CropPoints
import com.pcestari.freecamscanner.vision.NormPoint
import kotlinx.coroutines.flow.Flow

class DocumentRepository(
    private val dao: DocumentDao,
    private val storage: FileStorageManager,
    private val transaction: TransactionRunner,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    fun observeDocuments(): Flow<List<DocumentSummary>> = dao.observeDocumentSummaries()
    fun observeDocument(id: Long): Flow<DocumentEntity?> = dao.observeDocument(id)
    fun observePages(documentId: Long): Flow<List<PageEntity>> = dao.observePages(documentId)

    suspend fun getDocument(id: Long): DocumentEntity? = dao.getDocument(id)
    suspend fun getPages(documentId: Long): List<PageEntity> = dao.getPages(documentId)
    suspend fun getPage(id: Long): PageEntity? = dao.getPage(id)

    suspend fun createDocument(title: String): Long {
        val now = clock()
        return dao.insertDocument(
            DocumentEntity(title = title.trim().ifEmpty { "Documento" }, createdAt = now, updatedAt = now)
        )
    }

    suspend fun addPage(
        documentId: Long,
        rawPath: String,
        processedPath: String,
        cropPoints: List<NormPoint>,
        rotationDegrees: Int = 0,
        filterType: FilterType = FilterType.DEFAULT,
    ): Long = transaction.run {
        val index = dao.maxPageIndex(documentId) + 1
        val id = dao.insertPage(
            PageEntity(
                documentId = documentId,
                pageIndex = index,
                rawImagePath = rawPath,
                processedImagePath = processedPath,
                cropPointsJson = CropPoints.toJson(cropPoints),
                rotationDegrees = normalizeRotation(rotationDegrees),
                filterType = filterType.name,
            )
        )
        touchAndRefreshCover(documentId)
        id
    }

    suspend fun updatePage(page: PageEntity) = transaction.run {
        dao.updatePage(page.copy(rotationDegrees = normalizeRotation(page.rotationDegrees)))
        touchAndRefreshCover(page.documentId)
    }

    suspend fun renameDocument(id: Long, newTitle: String) {
        val doc = dao.getDocument(id) ?: return
        val title = newTitle.trim()
        if (title.isEmpty()) return
        dao.updateDocument(doc.copy(title = title, updatedAt = clock()))
    }

    suspend fun deleteDocument(id: Long) {
        dao.deleteDocument(id) // páginas removidas via CASCADE
        storage.deleteDocumentDir(id)
    }

    suspend fun deletePage(pageId: Long) {
        val page = dao.getPage(pageId) ?: return
        transaction.run {
            dao.deletePage(pageId)
            dao.getPages(page.documentId).forEachIndexed { index, p ->
                if (p.pageIndex != index) dao.updatePageIndex(p.id, index)
            }
            touchAndRefreshCover(page.documentId)
        }
        storage.deleteFiles(page.rawImagePath, page.processedImagePath)
    }

    /** Move a página da posição [from] para [to] e renumera os índices. */
    suspend fun movePage(documentId: Long, from: Int, to: Int) {
        val ordered = dao.getPages(documentId).toMutableList()
        if (from !in ordered.indices || to !in ordered.indices || from == to) return
        val moved = ordered.removeAt(from)
        ordered.add(to, moved)
        reorderPages(documentId, ordered.map { it.id })
    }

    /** Aplica uma nova ordem completa de páginas (lista de IDs). */
    suspend fun reorderPages(documentId: Long, orderedIds: List<Long>) = transaction.run {
        val current = dao.getPages(documentId).associateBy { it.id }
        orderedIds.filter { it in current }.forEachIndexed { index, id ->
            if (current.getValue(id).pageIndex != index) dao.updatePageIndex(id, index)
        }
        touchAndRefreshCover(documentId)
    }

    private suspend fun touchAndRefreshCover(documentId: Long) {
        val doc = dao.getDocument(documentId) ?: return
        val first = dao.getPages(documentId).firstOrNull()
        dao.updateDocument(doc.copy(updatedAt = clock(), coverPagePath = first?.processedImagePath))
    }

    companion object {
        fun normalizeRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360 / 90 * 90
    }
}
