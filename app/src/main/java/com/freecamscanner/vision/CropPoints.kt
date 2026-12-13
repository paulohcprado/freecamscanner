package com.freecamscanner.vision

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Ponto normalizado (0..1) independente do Android para permitir testes JVM puros. */
data class NormPoint(val x: Float, val y: Float) {
    fun clamped(): NormPoint = NormPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    fun distanceTo(other: NormPoint): Float = hypot(x - other.x, y - other.y)
}

object CropPoints {

    const val DEFAULT_MARGIN = 0.08f
    private const val MIN_AREA = 0.09f
    private const val MAX_AREA = 0.94f
    private const val MIN_SIDE = 0.12f
    private const val MIN_CORNER_ANGLE_DEG = 40.0
    private const val MAX_CORNER_ANGLE_DEG = 145.0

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
        return abs(sum) / 2f
    }

    /**
     * Avalia se 4 pontos formam um quadrilátero plausível de documento (não colapsado,
     * ângulos internos razoáveis e não colado nas 4 bordas da foto inteira).
     */
    fun isValidQuad(points: List<NormPoint>): Boolean {
        if (points.size != 4) return false
        val ordered = sortCorners(points.map { it.clamped() })
        val quadArea = area(ordered)
        if (quadArea < MIN_AREA || quadArea > MAX_AREA) return false

        // Rejeita retângulos que apenas abraçam o perímetro da própria foto
        val hugsFrame = ordered.all { (it.x <= 0.02f || it.x >= 0.98f) && (it.y <= 0.02f || it.y >= 0.98f) }
        if (hugsFrame && quadArea > 0.88f) return false

        for (i in 0..3) {
            val prev = ordered[(i + 3) % 4]
            val curr = ordered[i]
            val next = ordered[(i + 1) % 4]
            if (curr.distanceTo(next) < MIN_SIDE) return false
            val angle = interiorAngleDegrees(prev, curr, next)
            if (angle < MIN_CORNER_ANGLE_DEG || angle > MAX_CORNER_ANGLE_DEG) return false
        }
        return true
    }

    /**
     * Pontuação geométrica em [0f, 1f] para ranquear candidatos de recorte.
     * Favorece quadriláteros próximos de retângulos em perspectiva, com boa área e lados simétricos.
     */
    fun scoreQuad(points: List<NormPoint>): Float {
        if (!isValidQuad(points)) return 0f
        val ordered = sortCorners(points.map { it.clamped() })
        val quadArea = area(ordered)

        // Faixa ideal de área de documento enquadrado: 20% a 82%
        val areaScore = when {
            quadArea < 0.20f -> (quadArea / 0.20f).coerceIn(0f, 1f)
            quadArea <= 0.82f -> 1f
            else -> (1f - (quadArea - 0.82f) / 0.14f).coerceIn(0.2f, 1f)
        }

        val maxAngleDev = (0..3).maxOf { i ->
            abs(interiorAngleDegrees(ordered[(i + 3) % 4], ordered[i], ordered[(i + 1) % 4]) - 90.0)
        }.toFloat()
        val rectScore = (1f - maxAngleDev / 55f).coerceIn(0f, 1f)

        val top = ordered[0].distanceTo(ordered[1])
        val right = ordered[1].distanceTo(ordered[2])
        val bottom = ordered[2].distanceTo(ordered[3])
        val left = ordered[3].distanceTo(ordered[0])
        val horizSym = min(top, bottom) / max(top, bottom).coerceAtLeast(1e-4f)
        val vertSym = min(left, right) / max(left, right).coerceAtLeast(1e-4f)
        val symScore = (horizSym + vertSym) / 2f

        return (0.42f * rectScore + 0.33f * areaScore + 0.25f * symScore).coerceIn(0f, 1f)
    }

    /** Suavização temporal para o polígono em tempo real da câmera, evitando trepidação. */
    fun smoothCorners(
        previous: List<NormPoint>?,
        next: List<NormPoint>,
        alpha: Float = 0.45f,
        maxJump: Float = 0.25f,
    ): List<NormPoint> {
        if (previous == null || previous.size != 4 || next.size != 4) return next
        val maxDist = (0..3).maxOf { previous[it].distanceTo(next[it]) }
        if (maxDist > maxJump) return next
        return (0..3).map { i ->
            NormPoint(
                x = previous[i].x + (next[i].x - previous[i].x) * alpha,
                y = previous[i].y + (next[i].y - previous[i].y) * alpha,
            ).clamped()
        }
    }

    /**
     * Projeta coordenadas normalizadas (0..1) do frame da câmera (`frameW x frameH`)
     * para coordenadas normalizadas (0..1) de um `PreviewView` em modo `FILL_CENTER` (`viewW x viewH`).
     */
    fun projectFillCenter(
        points: List<NormPoint>,
        frameW: Int,
        frameH: Int,
        viewW: Float,
        viewH: Float,
    ): List<NormPoint> {
        if (frameW <= 0 || frameH <= 0 || viewW <= 0f || viewH <= 0f) return points
        val scale = max(viewW / frameW.toFloat(), viewH / frameH.toFloat())
        val scaledW = frameW * scale
        val scaledH = frameH * scale
        val offsetX = (viewW - scaledW) / 2f
        val offsetY = (viewH - scaledH) / 2f
        return points.map { pt ->
            val vx = (pt.x * scaledW + offsetX) / viewW
            val vy = (pt.y * scaledH + offsetY) / viewH
            NormPoint(vx, vy)
        }
    }

    private fun interiorAngleDegrees(a: NormPoint, b: NormPoint, c: NormPoint): Double {
        val bax = (a.x - b.x).toDouble()
        val bay = (a.y - b.y).toDouble()
        val bcx = (c.x - b.x).toDouble()
        val bcy = (c.y - b.y).toDouble()
        val mag = hypot(bax, bay) * hypot(bcx, bcy)
        if (mag < 1e-6) return 0.0
        val cosTheta = ((bax * bcx + bay * bcy) / mag).coerceIn(-1.0, 1.0)
        return acos(cosTheta) * (180.0 / PI)
    }
}
