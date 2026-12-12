package com.pcestari.freecamscanner.vision

import kotlin.math.atan2
import kotlin.math.hypot

/** Ponto normalizado (0..1) independente do Android para permitir testes JVM puros. */
data class NormPoint(val x: Float, val y: Float) {
    fun clamped(): NormPoint = NormPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    fun distanceTo(other: NormPoint): Float = hypot(x - other.x, y - other.y)
}

object CropPoints {

    const val DEFAULT_MARGIN = 0.08f

    /** Quadrilátero de fallback com margem (padrão 8%) em relação às bordas. */
    fun fallback(margin: Float = DEFAULT_MARGIN): List<NormPoint> = listOf(
        NormPoint(margin, margin),
        NormPoint(1f - margin, margin),
        NormPoint(1f - margin, 1f - margin),
        NormPoint(margin, 1f - margin),
    )

    val FULL: List<NormPoint> = fallback(0f)

    /**
     * Ordena 4 vértices em TL, TR, BR, BL (sentido horário em coordenadas de tela, y para baixo).
     * Ordena por ângulo em torno do centróide e rotaciona para começar no ponto de menor x+y.
     */
    fun sortCorners(points: List<NormPoint>): List<NormPoint> {
        require(points.size == 4) { "São necessários exatamente 4 pontos" }
        val cx = points.sumOf { it.x.toDouble() } / 4.0
        val cy = points.sumOf { it.y.toDouble() } / 4.0
        val byAngle = points.sortedBy { atan2(it.y - cy, it.x - cx) }
        val start = byAngle.indices.minBy { byAngle[it].x + byAngle[it].y }
        return List(4) { byAngle[(start + it) % 4] }
    }

    /** Serializa no formato JSON `[[x,y],[x,y],[x,y],[x,y]]`. */
    fun toJson(points: List<NormPoint>): String =
        points.joinToString(prefix = "[", postfix = "]", separator = ",") { "[${it.x},${it.y}]" }

    fun fromJson(json: String?): List<NormPoint> {
        if (json.isNullOrBlank()) return fallback()
        return runCatching {
            val numbers = Regex("-?\\d+(?:\\.\\d+)?(?:[eE]-?\\d+)?").findAll(json).map { it.value.toFloat() }.toList()
            require(numbers.size == 8)
            List(4) { i -> NormPoint(numbers[i * 2], numbers[i * 2 + 1]) }
        }.getOrElse { fallback() }
    }

    /** Área do polígono (fórmula do laço) em unidades normalizadas. */
    fun area(points: List<NormPoint>): Float {
        var sum = 0f
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return kotlin.math.abs(sum) / 2f
    }
}
