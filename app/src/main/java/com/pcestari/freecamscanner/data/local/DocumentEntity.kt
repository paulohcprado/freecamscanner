package com.pcestari.freecamscanner.data.local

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

/** Projeção usada na Home: documento + contagem de páginas. */
data class DocumentSummary(
    @Embedded val document: DocumentEntity,
    val pageCount: Int,
)
