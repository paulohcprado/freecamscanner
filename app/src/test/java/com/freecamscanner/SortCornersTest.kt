package com.freecamscanner

import com.freecamscanner.vision.CropPoints
import com.freecamscanner.vision.NormPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SortCornersTest {

    private val tl = NormPoint(0.10f, 0.12f)
    private val tr = NormPoint(0.92f, 0.08f)
    private val br = NormPoint(0.88f, 0.95f)
    private val bl = NormPoint(0.06f, 0.90f)
    private val expected = listOf(tl, tr, br, bl)

    @Test
    fun `ordena qualquer permutacao em TL TR BR BL`() {
        permutations(expected).forEach { perm ->
            assertEquals("Falhou para $perm", expected, CropPoints.sortCorners(perm))
        }
    }

    @Test
    fun `ordena quadrilatero levemente rotacionado`() {
        val a = NormPoint(0.30f, 0.05f) // topo
        val b = NormPoint(0.95f, 0.30f) // direita
        val c = NormPoint(0.70f, 0.95f) // base
        val d = NormPoint(0.05f, 0.70f) // esquerda
        val sorted = CropPoints.sortCorners(listOf(c, a, d, b))
        assertEquals(a, sorted[0])
        assertEquals(b, sorted[1])
        assertEquals(c, sorted[2])
        assertEquals(d, sorted[3])
    }

    @Test
    fun `fallback usa margem de 8 por cento`() {
        val pts = CropPoints.fallback()
        assertEquals(NormPoint(0.08f, 0.08f), pts[0])
        assertEquals(NormPoint(0.92f, 0.92f), pts[2])
        assertEquals(0.84f * 0.84f, CropPoints.area(pts), 1e-4f)
    }

    @Test
    fun `json ida e volta preserva pontos`() {
        val json = CropPoints.toJson(expected)
        assertEquals(expected, CropPoints.fromJson(json))
    }

    @Test
    fun `json invalido retorna fallback`() {
        assertEquals(CropPoints.fallback(), CropPoints.fromJson("lixo"))
        assertEquals(CropPoints.fallback(), CropPoints.fromJson(null))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `exige exatamente quatro pontos`() {
        CropPoints.sortCorners(listOf(tl, tr, br))
    }

    @Test
    fun `isValidQuad aceita folha bem enquadrada e rejeita bordas ou colapsos`() {
        val goodDoc = listOf(
            NormPoint(0.18f, 0.16f),
            NormPoint(0.84f, 0.19f),
            NormPoint(0.80f, 0.82f),
            NormPoint(0.14f, 0.79f),
        )
        assertTrue(CropPoints.isValidQuad(goodDoc))
        assertTrue(CropPoints.scoreQuad(goodDoc) > 0.75f)

        // Muito pequeno (< 9% da área)
        val tiny = listOf(
            NormPoint(0.40f, 0.40f),
            NormPoint(0.55f, 0.40f),
            NormPoint(0.55f, 0.55f),
            NormPoint(0.40f, 0.55f),
        )
        assertFalse(CropPoints.isValidQuad(tiny))
        assertEquals(0f, CropPoints.scoreQuad(tiny), 1e-5f)

        // Colado no perímetro inteiro da imagem
        val frameHug = listOf(
            NormPoint(0.00f, 0.00f),
            NormPoint(1.00f, 0.00f),
            NormPoint(1.00f, 1.00f),
            NormPoint(0.00f, 1.00f),
        )
        assertFalse(CropPoints.isValidQuad(frameHug))

        // Quadrilátero com ângulo extremo / colapsado
        val collapsed = listOf(
            NormPoint(0.10f, 0.10f),
            NormPoint(0.90f, 0.12f),
            NormPoint(0.89f, 0.14f),
            NormPoint(0.12f, 0.85f),
        )
        assertFalse(CropPoints.isValidQuad(collapsed))
    }

    @Test
    fun `scoreQuad prefere documento retangular bem formado a trapézio muito distorcido`() {
        val cleanDoc = listOf(
            NormPoint(0.20f, 0.15f),
            NormPoint(0.82f, 0.15f),
            NormPoint(0.82f, 0.82f),
            NormPoint(0.20f, 0.82f),
        )
        val skewed = listOf(
            NormPoint(0.35f, 0.15f),
            NormPoint(0.75f, 0.25f),
            NormPoint(0.92f, 0.82f),
            NormPoint(0.10f, 0.72f),
        )
        assertTrue(CropPoints.scoreQuad(cleanDoc) > CropPoints.scoreQuad(skewed))
    }

    @Test
    fun `smoothCorners interpola movimentos pequenos e salta em mudancas bruscas`() {
        val prev = listOf(
            NormPoint(0.20f, 0.20f),
            NormPoint(0.80f, 0.20f),
            NormPoint(0.80f, 0.80f),
            NormPoint(0.20f, 0.80f),
        )
        val close = listOf(
            NormPoint(0.24f, 0.20f),
            NormPoint(0.80f, 0.20f),
            NormPoint(0.80f, 0.80f),
            NormPoint(0.20f, 0.80f),
        )
        val smoothed = CropPoints.smoothCorners(prev, close, alpha = 0.5f)
        assertEquals(0.22f, smoothed[0].x, 1e-4f)

        val far = listOf(
            NormPoint(0.55f, 0.50f),
            NormPoint(0.90f, 0.50f),
            NormPoint(0.90f, 0.90f),
            NormPoint(0.55f, 0.90f),
        )
        val snapped = CropPoints.smoothCorners(prev, far, alpha = 0.5f, maxJump = 0.25f)
        assertEquals(far, snapped)
    }

    @Test
    fun `projectFillCenter mapeia frame 4 por 3 para tela 20 por 9 corretamente`() {
        // Frame 480x640 (3:4 portrait) em tela 1080x2400 (9:20):
        // scale = 2400 / 640 = 3.75 -> scaledW = 1800, offsetX = (1080 - 1800)/2 = -360
        // Ponto central (0.5, 0.5) continua em (0.5, 0.5)
        val center = CropPoints.projectFillCenter(
            listOf(NormPoint(0.5f, 0.5f)),
            frameW = 480,
            frameH = 640,
            viewW = 1080f,
            viewH = 2400f,
        ).single()
        assertEquals(0.5f, center.x, 1e-4f)
        assertEquals(0.5f, center.y, 1e-4f)

        // Borda esquerda visível da tela corresponde a x = 360 / 1800 = 0.2 do frame
        val leftEdge = CropPoints.projectFillCenter(
            listOf(NormPoint(0.2f, 0.0f)),
            frameW = 480,
            frameH = 640,
            viewW = 1080f,
            viewH = 2400f,
        ).single()
        assertEquals(0.0f, leftEdge.x, 1e-4f)
        assertEquals(0.0f, leftEdge.y, 1e-4f)
    }

    private fun <T> permutations(list: List<T>): List<List<T>> =
        if (list.size <= 1) listOf(list)
        else list.flatMap { item -> permutations(list - item).map { listOf(item) + it } }
}
