package com.pcestari.freecamscanner.domain.export

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.util.Log
import com.pcestari.freecamscanner.data.local.PageEntity
import com.pcestari.freecamscanner.vision.BitmapLoader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/** Exportação nativa para PDF (android.graphics.pdf.PdfDocument) e JPEG. */
class DocumentExporter {

    data class ExportResult(val files: List<File>, val totalBytes: Long, val estimatedBytes: Long)

    fun exportToPdf(pages: List<PageEntity>, qualityPreset: QualityPreset, outputFile: File): ExportResult {
        val estimated = estimate(pages, qualityPreset, ExportFormat.PDF)
        Log.i(TAG, "PDF estimado: ${ExportSizeEstimator.formatSize(estimated)}")
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { writePdf(pages, qualityPreset, it) }
        return ExportResult(listOf(outputFile), outputFile.length(), estimated)
    }

    fun exportToImages(
        pages: List<PageEntity>,
        qualityPreset: QualityPreset,
        outputDir: File,
        baseName: String = "Documento",
    ): ExportResult {
        val estimated = estimate(pages, qualityPreset, ExportFormat.IMAGES)
        outputDir.mkdirs()
        val files = pages.mapIndexedNotNull { index, page ->
            val bitmap = loadScaled(page, qualityPreset) ?: return@mapIndexedNotNull null
            try {
                val suffix = if (pages.size > 1) "_%02d".format(index + 1) else ""
                val file = File(outputDir, "$baseName$suffix.jpg")
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, qualityPreset.jpegQuality, it) }
                file
            } finally {
                bitmap.recycle()
            }
        }
        return ExportResult(files, files.sumOf { it.length() }, estimated)
    }

    /** Estimativa rápida baseada nas dimensões (sem decodificar pixels). */
    fun estimate(pages: List<PageEntity>, preset: QualityPreset, format: ExportFormat): Long {
        val sizes = pages.map { BitmapLoader.readSize(it.processedImagePath) }.filter { it.first > 0 && it.second > 0 }
        return ExportSizeEstimator.estimateBytes(sizes, preset, format)
    }

    /**
     * Estimativa medida: renderiza até [sampleCount] páginas em memória com o preset e extrapola.
     * Mais precisa que a heurística, pois considera a compressão real do conteúdo.
     */
    fun measureEstimate(pages: List<PageEntity>, preset: QualityPreset, format: ExportFormat, sampleCount: Int = 2): Long {
        if (pages.isEmpty()) return 0L
        val sample = pages.take(sampleCount)
        val buffer = ByteArrayOutputStream()
        when (format) {
            ExportFormat.PDF -> writePdf(sample, preset, buffer)
            ExportFormat.IMAGES -> sample.forEach { page ->
                loadScaled(page, preset)?.let { bmp ->
                    try { bmp.compress(Bitmap.CompressFormat.JPEG, preset.jpegQuality, buffer) } finally { bmp.recycle() }
                }
            }
        }
        return ExportSizeEstimator.extrapolate(buffer.size().toLong(), sample.size, pages.size)
    }

    private fun writePdf(pages: List<PageEntity>, preset: QualityPreset, out: OutputStream) {
        val pdf = PdfDocument()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        try {
            pages.forEachIndexed { index, page ->
                val bitmap = loadScaled(page, preset) ?: return@forEachIndexed
                try {
                    // Página com largura A4 (595 pt) e proporção da imagem.
                    val pageWidth = A4_WIDTH_PT
                    val pageHeight = (pageWidth * bitmap.height.toFloat() / bitmap.width).roundToInt().coerceAtLeast(1)
                    val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                    val pdfPage = pdf.startPage(info)
                    pdfPage.canvas.drawBitmap(bitmap, null, RectF(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat()), paint)
                    pdf.finishPage(pdfPage)
                } finally {
                    bitmap.recycle()
                }
            }
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    /** Carrega a página processada aplicando a escala do preset (com downsampling seguro). */
    private fun loadScaled(page: PageEntity, preset: QualityPreset): Bitmap? {
        val (w, h) = BitmapLoader.readSize(page.processedImagePath)
        if (w <= 0 || h <= 0) return null
        val targetSide = (maxOf(w, h) * preset.scale).roundToInt().coerceAtLeast(64)
        val bitmap = BitmapLoader.decodeFile(page.processedImagePath, targetSide) ?: return null
        // Flatten sobre branco (garante JPEG/PDF opacos)
        if (!bitmap.hasAlpha()) return bitmap
        val opaque = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(opaque).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(bitmap, 0f, 0f, null)
        }
        bitmap.recycle()
        return opaque
    }

    private companion object {
        const val TAG = "DocumentExporter"
        const val A4_WIDTH_PT = 595
    }
}
