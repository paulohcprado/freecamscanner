package com.freecamscanner.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverPagePath: String? = null,
)

/** ProjeÃ§Ã£o usada na Home: documento + contagem de pÃ¡ginas. */
data class DocumentSummary(
    @Embedded val document: DocumentEntity,
    val pageCount: Int,
)
