package com.pcestari.freecamscanner

import com.pcestari.freecamscanner.vision.CropPoints
import com.pcestari.freecamscanner.vision.NormPoint
import org.junit.Assert.assertEquals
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
        // começa no menor x+y e segue em sentido horário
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

    private fun <T> permutations(list: List<T>): List<List<T>> =
        if (list.size <= 1) listOf(list)
        else list.flatMap { item -> permutations(list - item).map { listOf(item) + it } }
}
