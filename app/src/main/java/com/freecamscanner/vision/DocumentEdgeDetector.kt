package com.freecamscanner.vision

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max

/**
 * Detector multi-estratégia de bordas de documentos (estilo CamScanner):
 * 1) Multi-Canny (35/110 + 70/190) com dilatação e contornos `RETR_LIST`;
 * 2) Segmentação de papel claro via canal L (LAB) + Otsu + fechamento morfológico (supera espirais/ruído de fundo);
 * 3) Limiar adaptativo Gaussiano para iluminação irregular.
 *
 * Todos os candidatos são convertidos em quadriláteros (direto e via `convexHull`) com múltiplos
 * epsilons de `approxPolyDP` e ranqueados por qualidade geométrica em [CropPoints.scoreQuad].
 */
class DocumentEdgeDetector {

    private data class Candidate(val points: List<NormPoint>, val score: Float)

    fun detect(bitmap: Bitmap): List<NormPoint> {
        if (!OpenCvInitializer.isReady) return CropPoints.fallback()
        return try {
            detectInternal(bitmap) ?: CropPoints.fallback()
        } catch (t: Throwable) {
            Log.w(TAG, "Falha na detecção automática de bordas", t)
            CropPoints.fallback()
        }
    }

    private fun detectInternal(bitmap: Bitmap): List<NormPoint>? {
        val srcRgba = Mat()
        val resized = Mat()
        val rgb = Mat()
        val gray = Mat()
        val blurred = Mat()
        val bilateral = Mat()
        val lab = Mat()
        val labChannels = ArrayList<Mat>(3)

        try {
            Utils.bitmapToMat(bitmap, srcRgba)
            if (srcRgba.empty()) return null

            val origW = srcRgba.cols().toDouble()
            val origH = srcRgba.rows().toDouble()
            val scale = if (max(origW, origH) > WORK_SIDE) WORK_SIDE / max(origW, origH) else 1.0
            val workW = max(1, (origW * scale).toInt())
            val workH = max(1, (origH * scale).toInt())

            Imgproc.resize(srcRgba, resized, Size(workW.toDouble(), workH.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.cvtColor(resized, rgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            Imgproc.bilateralFilter(blurred, bilateral, 7, 50.0, 50.0)

            var best: Candidate? = null
            fun consider(candidate: Candidate?) {
                if (candidate != null && (best == null || candidate.score > best!!.score)) {
                    best = candidate
                }
            }

            // Estratégia 1: Multi-Canny + dilatação (RETR_LIST para não ignorar folhas sobre mesas/notebooks)
            consider(detectByMultiCanny(bilateral, workW, workH, bonus = 0.04f))

            // Estratégia 2: Segmentação por luminância (LAB L + Otsu + Morph Close/Open)
            // Excelente para folhas brancas/claras com espiral sobre mesa de madeira, teclado ou notebook.
            Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, labChannels)
            if (labChannels.isNotEmpty()) {
                consider(detectByBrightPaper(labChannels[0], workW, workH, bonus = 0.06f))
            }

            // Estratégia 3: Limiar adaptativo para sombras/luz irregular
            consider(detectByAdaptive(blurred, workW, workH, bonus = 0.0f))

            return best?.points
        } finally {
            srcRgba.release()
            resized.release()
            rgb.release()
            gray.release()
            blurred.release()
            bilateral.release()
            lab.release()
            labChannels.forEach { it.release() }
        }
    }

    private fun detectByMultiCanny(source: Mat, workW: Int, workH: Int, bonus: Float): Candidate? {
        val closed = Mat()
        val edges1 = Mat()
        val edges2 = Mat()
        val combined = Mat()
        val closeKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        val dilateKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        return try {
            Imgproc.morphologyEx(source, closed, Imgproc.MORPH_CLOSE, closeKernel)
            Imgproc.Canny(closed, edges1, 35.0, 110.0)
            Imgproc.Canny(closed, edges2, 70.0, 190.0)
            Core.bitwise_or(edges1, edges2, combined)
            Imgproc.dilate(combined, combined, dilateKernel, Point(-1.0, -1.0), 2)
            findBestQuad(combined, workW, workH, bonus)
        } finally {
            closed.release()
            edges1.release()
            edges2.release()
            combined.release()
            closeKernel.release()
            dilateKernel.release()
        }
    }

    private fun detectByBrightPaper(lChannel: Mat, workW: Int, workH: Int, bonus: Float): Candidate? {
        val smooth = Mat()
        val binary = Mat()
        val morphed = Mat()
        val closeKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(11.0, 11.0))
        val openKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        return try {
            Imgproc.medianBlur(lChannel, smooth, 9)
            Imgproc.threshold(smooth, binary, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
            // Fecha pequenas falhas (ex.: arames do espiral, textos perto da borda)
            Imgproc.morphologyEx(binary, morphed, Imgproc.MORPH_CLOSE, closeKernel)
            Imgproc.morphologyEx(morphed, morphed, Imgproc.MORPH_OPEN, openKernel)
            findBestQuad(morphed, workW, workH, bonus)
        } finally {
            smooth.release()
            binary.release()
            morphed.release()
            closeKernel.release()
            openKernel.release()
        }
    }

    private fun detectByAdaptive(blurred: Mat, workW: Int, workH: Int, bonus: Float): Candidate? {
        val adaptive = Mat()
        val morphed = Mat()
        val closeKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0))
        return try {
            Imgproc.adaptiveThreshold(
                blurred, adaptive, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 25, 4.0,
            )
            Imgproc.morphologyEx(adaptive, morphed, Imgproc.MORPH_CLOSE, closeKernel)
            findBestQuad(morphed, workW, workH, bonus)
        } finally {
            adaptive.release()
            morphed.release()
            closeKernel.release()
        }
    }

    private fun findBestQuad(binaryOrEdges: Mat, workW: Int, workH: Int, bonus: Float): Candidate? {
        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        return try {
            Imgproc.findContours(binaryOrEdges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            val imgArea = workW.toDouble() * workH.toDouble()
            val topContours = contours
                .map { it to abs(Imgproc.contourArea(it)) }
                .filter { (_, area) -> area >= imgArea * MIN_CONTOUR_AREA_RATIO && area <= imgArea * MAX_CONTOUR_AREA_RATIO }
                .sortedByDescending { it.second }
                .take(15)

            var best: Candidate? = null
            for ((contour, _) in topContours) {
                // Tenta contorno original e também convexHull (contorna espirais e bordas serrilhadas)
                evaluateContour(contour, workW, workH, bonus)?.let {
                    if (best == null || it.score > best!!.score) best = it
                }
                val hullIdx = MatOfInt()
                val hullContour = MatOfPoint()
                try {
                    Imgproc.convexHull(contour, hullIdx)
                    val contourArr = contour.toArray()
                    val hullPts = hullIdx.toArray().map { contourArr[it] }.toTypedArray()
                    hullContour.fromArray(*hullPts)
                    evaluateContour(hullContour, workW, workH, bonus)?.let {
                        if (best == null || it.score > best!!.score) best = it
                    }
                } finally {
                    hullIdx.release()
                    hullContour.release()
                }
            }
            best
        } finally {
            hierarchy.release()
            contours.forEach { it.release() }
        }
    }

    private fun evaluateContour(contour: MatOfPoint, workW: Int, workH: Int, bonus: Float): Candidate? {
        val curve = MatOfPoint2f(*contour.toArray())
        val approx = MatOfPoint2f()
        return try {
            val peri = Imgproc.arcLength(curve, true)
            if (peri <= 0.0) return null
            var best: Candidate? = null
            for (eps in APPROX_EPSILONS) {
                Imgproc.approxPolyDP(curve, approx, eps * peri, true)
                val pts = approx.toArray()
                if (pts.size == 4) {
                    val poly = MatOfPoint(*pts)
                    val convex = Imgproc.isContourConvex(poly)
                    poly.release()
                    if (!convex) continue
                    val normalized = pts.map { pt ->
                        NormPoint(
                            x = (pt.x / workW.toDouble()).toFloat(),
                            y = (pt.y / workH.toDouble()).toFloat(),
                        ).clamped()
                    }
                    val ordered = CropPoints.sortCorners(normalized)
                    val baseScore = CropPoints.scoreQuad(ordered)
                    if (baseScore > 0f) {
                        val total = baseScore + bonus
                        if (best == null || total > best!!.score) {
                            best = Candidate(ordered, total)
                        }
                    }
                }
            }
            best
        } finally {
            curve.release()
            approx.release()
        }
    }

    private companion object {
        const val TAG = "DocumentEdgeDetector"
        const val WORK_SIDE = 560.0
        const val MIN_CONTOUR_AREA_RATIO = 0.09
        const val MAX_CONTOUR_AREA_RATIO = 0.94
        val APPROX_EPSILONS = doubleArrayOf(0.02, 0.03, 0.045)
    }
}
