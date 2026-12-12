package com.pcestari.freecamscanner.vision

import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max

/**
 * Detecta automaticamente os 4 vértices de um documento:
 * redimensionamento <= 500px + cinza + GaussianBlur + bilateralFilter +
 * MORPH_CLOSE (5x5) + Canny múltiplo (50/150 e 75/200) + dilatação + findContours.
 */
class DocumentEdgeDetector {

    companion object {
        private const val TAG = "DocumentEdgeDetector"
        private const val WORK_SIDE = 500.0
        private const val MIN_AREA_RATIO = 0.10
        private const val MAX_AREA_RATIO = 0.95
    }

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
        val gray = Mat()
        val blurred = Mat()
        val bilateral = Mat()
        val closed = Mat()
        val edges1 = Mat()
        val edges2 = Mat()
        val combinedEdges = Mat()
        val closeKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        val dilateKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))

        try {
            Utils.bitmapToMat(bitmap, srcRgba)
            if (srcRgba.empty()) return null

            val origW = srcRgba.cols().toDouble()
            val origH = srcRgba.rows().toDouble()
            val maxSide = max(origW, origH)
            val scale = if (maxSide > WORK_SIDE) WORK_SIDE / maxSide else 1.0

            val workW = max(1, (origW * scale).toInt())
            val workH = max(1, (origH * scale).toInt())
            Imgproc.resize(srcRgba, resized, Size(workW.toDouble(), workH.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)

            Imgproc.cvtColor(resized, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            Imgproc.bilateralFilter(blurred, bilateral, 7, 50.0, 50.0)
            Imgproc.morphologyEx(bilateral, closed, Imgproc.MORPH_CLOSE, closeKernel)

            Imgproc.Canny(closed, edges1, 50.0, 150.0)
            Imgproc.Canny(closed, edges2, 75.0, 200.0)
            Core.bitwise_or(edges1, edges2, combinedEdges)
            Imgproc.dilate(combinedEdges, combinedEdges, dilateKernel)

            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            try {
                Imgproc.findContours(combinedEdges, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                val imgArea = (workW * workH).toDouble()
                var bestQuad: Array<Point>? = null
                var bestArea = 0.0

                for (contour in contours) {
                    val area = abs(Imgproc.contourArea(contour))
                    if (area < imgArea * MIN_AREA_RATIO || area > imgArea * MAX_AREA_RATIO) continue

                    val curve = MatOfPoint2f(*contour.toArray())
                    val approx = MatOfPoint2f()
                    try {
                        val peri = Imgproc.arcLength(curve, true)
                        Imgproc.approxPolyDP(curve, approx, 0.02 * peri, true)
                        val pts = approx.toArray()
                        if (pts.size == 4) {
                            val approxContour = MatOfPoint(*pts)
                            val isConvex = Imgproc.isContourConvex(approxContour)
                            approxContour.release()
                            if (isConvex && area > bestArea) {
                                bestArea = area
                                bestQuad = pts
                            }
                        }
                    } finally {
                        curve.release()
                        approx.release()
                    }
                }

                val quad = bestQuad ?: return null
                val ordered = orderPoints(quad)
                return ordered.map { pt ->
                    NormPoint(
                        x = (pt.x / workW.toDouble()).toFloat().coerceIn(0f, 1f),
                        y = (pt.y / workH.toDouble()).toFloat().coerceIn(0f, 1f)
                    )
                }
            } finally {
                hierarchy.release()
                contours.forEach { it.release() }
            }
        } finally {
            srcRgba.release()
            resized.release()
            gray.release()
            blurred.release()
            bilateral.release()
            closed.release()
            edges1.release()
            edges2.release()
            combinedEdges.release()
            closeKernel.release()
            dilateKernel.release()
        }
    }

    private fun orderPoints(pts: Array<Point>): List<Point> {
        val sortedBySum = pts.sortedBy { it.x + it.y }
        val topLeft = sortedBySum.first()
        val bottomRight = sortedBySum.last()

        val remaining = pts.filter { it != topLeft && it != bottomRight }
        val topRight = remaining.maxByOrNull { it.x - it.y } ?: remaining[0]
        val bottomLeft = remaining.minByOrNull { it.x - it.y } ?: remaining[1]

        return listOf(topLeft, topRight, bottomRight, bottomLeft)
    }
}