package com.pcestari.freecamscanner.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    // ---------- Documentos ----------
    @Query(
        """
        SELECT d.*, (SELECT COUNT(*) FROM pages p WHERE p.documentId = d.id) AS pageCount
        FROM documents d
        ORDER BY d.updatedAt DESC
        """
    )
    fun observeDocumentSummaries(): Flow<List<DocumentSummary>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeDocument(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getDocument(id: Long): DocumentEntity?

    @Insert
    suspend fun insertDocument(document: DocumentEntity): Long

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: Long)

    // ---------- Páginas ----------
    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY pageIndex ASC")
    fun observePages(documentId: Long): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY pageIndex ASC")
    suspend fun getPages(documentId: Long): List<PageEntity>

    @Query("SELECT * FROM pages WHERE id = :id")
    suspend fun getPage(id: Long): PageEntity?

    @Query("SELECT COALESCE(MAX(pageIndex), -1) FROM pages WHERE documentId = :documentId")
    suspend fun maxPageIndex(documentId: Long): Int

    @Insert
    suspend fun insertPage(page: PageEntity): Long

    @Update
    suspend fun updatePage(page: PageEntity)

    /** Reordenação: atualiza apenas a posição da página. */
    @Query("UPDATE pages SET pageIndex = :pageIndex WHERE id = :pageId")
    suspend fun updatePageIndex(pageId: Long, pageIndex: Int)

    @Query("DELETE FROM pages WHERE id = :id")
    suspend fun deletePage(id: Long)
}
