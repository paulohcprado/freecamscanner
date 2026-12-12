package com.pcestari.freecamscanner

import com.pcestari.freecamscanner.domain.export.ExportFormat
import com.pcestari.freecamscanner.domain.export.ExportSizeEstimator
import com.pcestari.freecamscanner.domain.export.QualityPreset
import com.pcestari.freecamscanner.vision.BitmapLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSizeEstimatorTest {

    private val pages = listOf(2000 to 2800, 2000 to 2800, 1800 to 2400)

    @Test
    fun `escala de pixels respeita o preset`() {
        assertEquals(2000L * 2800L, ExportSizeEstimator.scaledPixels(2000, 2800, QualityPreset.ORIGINAL))
        assertEquals(1000L * 1400L, ExportSizeEstimator.scaledPixels(2000, 2800, QualityPreset.MEDIUM))
        assertEquals(500L * 700L, ExportSizeEstimator.scaledPixels(2000, 2800, QualityPreset.LOW))
        assertEquals(1600L * 2240L, ExportSizeEstimator.scaledPixels(2000, 2800, QualityPreset.HIGH))
    }

    @Test
    fun `tamanho diminui monotonicamente com a qualidade`() {
        ExportFormat.entries.forEach { format ->
            val sizes = QualityPreset.entries.map { ExportSizeEstimator.estimateBytes(pages, it, format) }
            for (i in 1 until sizes.size) assertTrue("$format: ${sizes[i]} >= ${sizes[i - 1]}", sizes[i] < sizes[i - 1])
        }
    }

    @Test
    fun `pdf inclui overhead sobre as imagens`() {
        val img = ExportSizeEstimator.estimateBytes(pages, QualityPreset.HIGH, ExportFormat.IMAGES)
        val pdf = ExportSizeEstimator.estimateBytes(pages, QualityPreset.HIGH, ExportFormat.PDF)
        assertEquals(1_200L + 600L * pages.size, pdf - img)
    }

    @Test
    fun `lista vazia resulta em zero`() {
        assertEquals(0L, ExportSizeEstimator.estimateBytes(emptyList(), QualityPreset.ORIGINAL, ExportFormat.PDF))
    }

    @Test
    fun `extrapolacao por amostra`() {
        assertEquals(1_000L, ExportSizeEstimator.extrapolate(200L, 2, 10))
        assertEquals(0L, ExportSizeEstimator.extrapolate(200L, 0, 10))
    }

    @Test
    fun `formata KB e MB`() {
        assertEquals("512 B", ExportSizeEstimator.formatSize(512))
        assertEquals("350 KB", ExportSizeEstimator.formatSize(350L * 1024))
        assertEquals("2,5 MB", ExportSizeEstimator.formatSize((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `inSampleSize mantem lado maior acima do limite`() {
        assertEquals(1, BitmapLoader.calculateInSampleSize(2000, 1500, 2400))
        assertEquals(1, BitmapLoader.calculateInSampleSize(4000, 3000, 2400))
        assertEquals(2, BitmapLoader.calculateInSampleSize(4800, 3600, 2400))
        assertEquals(4, BitmapLoader.calculateInSampleSize(12000, 9000, 2400))
    }
}
