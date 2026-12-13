package com.freecamscanner

import com.freecamscanner.data.local.DocumentDao
import com.freecamscanner.data.local.DocumentEntity
import com.freecamscanner.data.local.DocumentSummary
import com.freecamscanner.data.local.FileStorageManager
import com.freecamscanner.data.local.PageEntity
import com.freecamscanner.data.local.TransactionRunner
import com.freecamscanner.data.repository.DocumentRepository
import com.freecamscanner.domain.model.FilterType
import com.freecamscanner.vision.CropPoints
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DocumentRepositoryTest {

    private lateinit var root: File
    private lateinit var dao: FakeDocumentDao
    private lateinit var storage: FileStorageManager
    private lateinit var repo: DocumentRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        root = Files.createTempDirectory("fcs").toFile()
        dao = FakeDocumentDao()
        storage = FileStorageManager(File(root, "scans"), File(root, "exports"))
        repo = DocumentRepository(dao, storage, ImmediateTransaction, clock = { now++ })
    }

    @After
    fun tearDown() { root.deleteRecursively() }

    private suspend fun addPages(docId: Long, count: Int): List<Long> = (0 until count).map {
        val files = storage.newPageFiles(docId)
        files.raw.writeText("raw$it"); files.processed.writeText("proc$it")
        repo.addPage(docId, files.raw.absolutePath, files.processed.absolutePath, CropPoints.fallback(), 0, FilterType.MAGIC_COLOR)
    }

    @Test
    fun `cria documento e adiciona paginas com indices sequenciais`() = runTest {
        val id = repo.createDocument("  Contrato  ")
        addPages(id, 3)
        val pages = repo.getPages(id)
        assertEquals(listOf(0, 1, 2), pages.map { it.pageIndex })
        assertEquals("Contrato", repo.getDocument(id)!!.title)
        assertEquals(pages.first().processedImagePath, repo.getDocument(id)!!.coverPagePath)
        val summary = repo.observeDocuments().first().single()
        assertEquals(3, summary.pageCount)
    }

    @Test
    fun `move pagina e atualiza pageIndex e capa`() = runTest {
        val id = repo.createDocument("Doc")
        val ids = addPages(id, 4)
        repo.movePage(id, from = 3, to = 0)
        val ordered = repo.getPages(id)
        assertEquals(listOf(ids[3], ids[0], ids[1], ids[2]), ordered.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), ordered.map { it.pageIndex })
        assertEquals(ordered.first().processedImagePath, repo.getDocument(id)!!.coverPagePath)
    }

    @Test
    fun `reorderPages aplica ordem completa`() = runTest {
        val id = repo.createDocument("Doc")
        val ids = addPages(id, 3)
        repo.reorderPages(id, ids.reversed())
        assertEquals(ids.reversed(), repo.getPages(id).map { it.id })
    }

    @Test
    fun `excluir pagina remove arquivos e renumera`() = runTest {
        val id = repo.createDocument("Doc")
        val ids = addPages(id, 3)
        val victim = repo.getPage(ids[1])!!
        repo.deletePage(ids[1])
        assertFalse(File(victim.rawImagePath).exists())
        assertFalse(File(victim.processedImagePath).exists())
        assertEquals(listOf(0, 1), repo.getPages(id).map { it.pageIndex })
        assertEquals(listOf(ids[0], ids[2]), repo.getPages(id).map { it.id })
    }

    @Test
    fun `excluir documento remove pasta e paginas`() = runTest {
        val id = repo.createDocument("Doc")
        addPages(id, 2)
        val dir = File(root, "scans/$id")
        assertTrue(dir.exists())
        repo.deleteDocument(id)
        assertNull(repo.getDocument(id))
        assertTrue(repo.getPages(id).isEmpty())
        assertFalse(dir.exists())
    }

    @Test
    fun `renomear ignora titulo vazio`() = runTest {
        val id = repo.createDocument("Original")
        repo.renameDocument(id, "   ")
        assertEquals("Original", repo.getDocument(id)!!.title)
        repo.renameDocument(id, "Novo nome")
        assertEquals("Novo nome", repo.getDocument(id)!!.title)
    }

    @Test
    fun `rotacao e normalizada em multiplos de 90`() {
        assertEquals(0, DocumentRepository.normalizeRotation(360))
        assertEquals(90, DocumentRepository.normalizeRotation(450))
        assertEquals(270, DocumentRepository.normalizeRotation(-90))
    }

    @Test
    fun `excluir ultima pagina limpa capa do documento`() = runTest {
        val id = repo.createDocument("Doc")
        val ids = addPages(id, 1)
        repo.deletePage(ids.single())
        assertTrue(repo.getPages(id).isEmpty())
        assertNull(repo.getDocument(id)!!.coverPagePath)
    }

    @Test
    fun `filterType fromName faz fallback para ORIGINAL`() {
        assertEquals(FilterType.MAGIC_COLOR, FilterType.fromName("MAGIC_COLOR"))
        assertEquals(FilterType.ORIGINAL, FilterType.fromName("DESCONHECIDO"))
        assertEquals(FilterType.ORIGINAL, FilterType.fromName(null))
    }
}

private object ImmediateTransaction : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T = block()
}

/** DAO em memÃ³ria que imita Room (incluindo ON DELETE CASCADE). */
private class FakeDocumentDao : DocumentDao {
    private val docs = MutableStateFlow<Map<Long, DocumentEntity>>(emptyMap())
    private val pages = MutableStateFlow<Map<Long, PageEntity>>(emptyMap())
    private var nextDocId = 1L
    private var nextPageId = 1L

    override fun observeDocumentSummaries(): Flow<List<DocumentSummary>> = combine(docs, pages) { d, p ->
        d.values.sortedByDescending { it.updatedAt }.map { doc -> DocumentSummary(doc, p.values.count { it.documentId == doc.id }) }
    }
    override fun observeDocument(id: Long): Flow<DocumentEntity?> = docs.map { it[id] }
    override suspend fun getDocument(id: Long) = docs.value[id]
    override suspend fun insertDocument(document: DocumentEntity): Long {
        val id = nextDocId++
        docs.value = docs.value + (id to document.copy(id = id))
        return id
    }
    override suspend fun updateDocument(document: DocumentEntity) { docs.value = docs.value + (document.id to document) }
    override suspend fun deleteDocument(id: Long) {
        docs.value = docs.value - id
        pages.value = pages.value.filterValues { it.documentId != id }
    }
    override fun observePages(documentId: Long): Flow<List<PageEntity>> =
        pages.map { m -> m.values.filter { it.documentId == documentId }.sortedBy { it.pageIndex } }
    override suspend fun getPages(documentId: Long) =
        pages.value.values.filter { it.documentId == documentId }.sortedBy { it.pageIndex }
    override suspend fun getPage(id: Long) = pages.value[id]
    override suspend fun maxPageIndex(documentId: Long) = getPages(documentId).maxOfOrNull { it.pageIndex } ?: -1
    override suspend fun insertPage(page: PageEntity): Long {
        val id = nextPageId++
        pages.value = pages.value + (id to page.copy(id = id))
        return id
    }
    override suspend fun updatePage(page: PageEntity) { pages.value = pages.value + (page.id to page) }
    override suspend fun updatePageIndex(pageId: Long, pageIndex: Int) {
        val p = pages.value[pageId] ?: return
        pages.value = pages.value + (pageId to p.copy(pageIndex = pageIndex))
    }
    override suspend fun deletePage(id: Long) { pages.value = pages.value - id }
}
