package com.freecamscanner.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("documentId")],
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val pageIndex: Int,
    val rawImagePath: String,
    val processedImagePath: String,
    /** VÃ©rtices normalizados (0..1) na ordem TL, TR, BR, BL. Ver [com.freecamscanner.vision.CropPoints]. */
    val cropPointsJson: String,
    val rotationDegrees: Int = 0,
    /** Nome de [com.freecamscanner.domain.model.FilterType]. */
    val filterType: String,
)
