package com.freecamscanner.domain.export

import java.util.Locale
import kotlin.math.roundToLong

enum class QualityPreset(val label: String, val scale: Float, val jpegQuality: Int) {
    ORIGINAL("Original", 1.00f, 95),
    HIGH("Alta", 0.80f, 85),
    MEDIUM("MÃ©dia", 0.50f, 75),
    LOW("Baixa", 0.25f, 60),
}

enum class ExportFormat(val label: String) {
    PDF("PDF Ãšnico"),
    IMAGES("Imagens (JPG)"),
}

/** CÃ¡lculo puro (sem Android) do tamanho estimado da exportaÃ§Ã£o. */
object ExportSizeEstimator {

    private const val PDF_BASE_OVERHEAD = 1_200L
    private const val PDF_PAGE_OVERHEAD = 600L

    /** Bytes por pixel mÃ©dios de JPEG em documentos digitalizados, por qualidade. */
    fun jpegBytesPerPixel(quality: Int): Double = when {
        quality >= 95 -> 0.48
        quality >= 85 -> 0.26
        quality >= 75 -> 0.18
        quality >= 60 -> 0.13
        else -> 0.10
    }

    fun scaledPixels(width: Int, height: Int, preset: QualityPreset): Long {
        val w = (width * preset.scale).roundToLong().coerceAtLeast(1)
        val h = (height * preset.scale).roundToLong().coerceAtLeast(1)
        return w * h
    }

    /** Estimativa heurÃ­stica a partir das dimensÃµes das pÃ¡ginas. */
    fun estimateBytes(pageSizes: List<Pair<Int, Int>>, preset: QualityPreset, format: ExportFormat): Long {
        if (pageSizes.isEmpty()) return 0L
        val bpp = jpegBytesPerPixel(preset.jpegQuality)
        val imageBytes = pageSizes.sumOf { (w, h) -> (scaledPixels(w, h, preset) * bpp).roundToLong() }
        return when (format) {
            ExportFormat.IMAGES -> imageBytes
            ExportFormat.PDF -> imageBytes + PDF_BASE_OVERHEAD + PDF_PAGE_OVERHEAD * pageSizes.size
        }
    }

    /** Extrapola uma amostra medida (bytes de N pÃ¡ginas) para o total de pÃ¡ginas. */
    fun extrapolate(sampleBytes: Long, sampledPages: Int, totalPages: Int): Long {
        if (sampledPages <= 0 || totalPages <= 0) return 0L
        return (sampleBytes.toDouble() / sampledPages * totalPages).roundToLong()
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale("pt", "BR"), "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale("pt", "BR"), "%.1f MB", mb)
    }
}
