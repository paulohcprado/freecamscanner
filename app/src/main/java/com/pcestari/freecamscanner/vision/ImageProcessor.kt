package com.pcestari.freecamscanner.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import com.pcestari.freecamscanner.domain.model.FilterType
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Correção de perspectiva + rotação e filtros do Estúdio Mágico.
 * Todos os objetos [Mat] são liberados em blocos try/finally.
 */
class ImageProcessor {

    /** Pipeline completo: recorte em perspectiva + rotação + filtro. */
    fun process(source: Bitmap, points: List<NormPoint>, rotation: Int, filter: FilterType): Bitmap {
        val warped = applyPerspectiveTransform(source, points, rotation)
        val filtered = applyFilter(warped, filter)
        if (filtered !== warped && warped !== source) warped.recycle()
        return filtered
    }

    fun applyPerspectiveTransform(bitmap: Bitmap, points: List<NormPoint>, rotation: Int): Bitmap {
        val corners = CropPoints.sortCorners(points.map { it.clamped() })
        val px = corners.map { Point(it.x.toDouble() * (bitmap.width - 1), it.y.toDouble() * (bitmap.height - 1)) }
        val (tl, tr, br, bl) = px
        val outW = max(dist(tl, tr), dist(bl, br)).roundToInt().coerceAtLeast(16)
        val outH = max(dist(tl, bl), dist(tr, br)).roundToInt().coerceAtLeast(16)

        if (!OpenCvInitializer.isReady) return fallbackPerspective(bitmap, px, outW, outH, rotation)

        val src = Mat()
        val warped = Mat()
        val rotated = Mat()
        val srcPts = MatOfPoint2f(tl, tr, br, bl)
        val dstPts = MatOfPoint2f(
            Point(0.0, 0.0), Point(outW - 1.0, 0.0),
            Point(outW - 1.0, outH - 1.0), Point(0.0, outH - 1.0),
        )
        var transform: Mat? = null
        try {
            Utils.bitmapToMat(bitmap, src)
            transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)
            Imgproc.warpPerspective(
                src, warped, transform, Size(outW.toDouble(), outH.toDouble()),
                Imgproc.INTER_LINEAR, Core.BORDER_REPLICATE,
            )
            val result = when (normalize(rotation)) {
                90 -> { Core.rotate(warped, rotated, Core.ROTATE_90_CLOCKWISE); rotated }
                180 -> { Core.rotate(warped, rotated, Core.ROTATE_180); rotated }
                270 -> { Core.rotate(warped, rotated, Core.ROTATE_90_COUNTERCLOCKWISE); rotated }
                else -> warped
            }
            return matToBitmap(result)
        } finally {
            src.release(); warped.release(); rotated.release()
            srcPts.release(); dstPts.release(); transform?.release()
        }
    }

    fun applyFilter(bitmap: Bitmap, filterType: FilterType): Bitmap {
        if (filterType == FilterType.ORIGINAL) return bitmap
        if (!OpenCvInitializer.isReady) return fallbackFilter(bitmap, filterType)
        return try {
            when (filterType) {
                FilterType.MAGIC_COLOR -> magicColor(bitmap)
                FilterType.CLEAR_DOC -> clearDoc(bitmap)
                FilterType.BW_HIGH_CONTRAST -> blackAndWhite(bitmap)
                FilterType.GRAYSCALE -> grayscale(bitmap)
                FilterType.ORIGINAL -> bitmap
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Falha ao aplicar filtro $filterType", t)
            fallbackFilter(bitmap, filterType)
        }
    }

    // ------------------------------------------------------------------ Filtros OpenCV

    /** LAB + CLAHE no canal L (remove sombras) + reforço de saturação (assinaturas/carimbos). */
    private fun magicColor(bitmap: Bitmap): Bitmap {
        val rgba = Mat(); val rgb = Mat(); val lab = Mat(); val hsv = Mat()
        val labChannels = ArrayList<Mat>(3)
        val hsvChannels = ArrayList<Mat>(3)
        val clahe = Imgproc.createCLAHE(2.2, Size(8.0, 8.0))
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, labChannels)
            clahe.apply(labChannels[0], labChannels[0])
            // leve clareamento global do papel
            labChannels[0].convertTo(labChannels[0], -1, 1.06, 6.0)
            Core.merge(labChannels, lab)
            Imgproc.cvtColor(lab, rgb, Imgproc.COLOR_Lab2RGB)

            Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
            Core.split(hsv, hsvChannels)
            hsvChannels[1].convertTo(hsvChannels[1], -1, 1.35, 0.0)
            Core.merge(hsvChannels, hsv)
            Imgproc.cvtColor(hsv, rgb, Imgproc.COLOR_HSV2RGB)
            return matToBitmap(rgb)
        } finally {
            rgba.release(); rgb.release(); lab.release(); hsv.release()
            labChannels.forEach { it.release() }
            hsvChannels.forEach { it.release() }
        }
    }

    /** Estima o fundo iluminado (dilatação + blur largo) e divide a imagem por ele (Core.divide). */
    private fun clearDoc(bitmap: Bitmap): Bitmap {
        val rgba = Mat(); val rgb = Mat()
        val channels = ArrayList<Mat>(3)
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0))
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Core.split(rgb, channels)
            val workScale = 0.25
            for (ch in channels) {
                val small = Mat(); val bg = Mat(); val bgFull = Mat()
                try {
                    Imgproc.resize(ch, small, Size(), workScale, workScale, Imgproc.INTER_AREA)
                    Imgproc.dilate(small, bg, kernel)
                    Imgproc.medianBlur(bg, bg, 21)
                    Imgproc.resize(bg, bgFull, ch.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
                    Core.divide(ch, bgFull, ch, 255.0)
                    Core.normalize(ch, ch, 0.0, 255.0, Core.NORM_MINMAX, CvType.CV_8UC1)
                } finally {
                    small.release(); bg.release(); bgFull.release()
                }
            }
            Core.merge(channels, rgb)
            return matToBitmap(rgb)
        } finally {
            rgba.release(); rgb.release(); kernel.release()
            channels.forEach { it.release() }
        }
    }

    /** Binarização adaptativa Gaussiana para textos pequenos. */
    private fun blackAndWhite(bitmap: Bitmap): Bitmap {
        val rgba = Mat(); val gray = Mat(); val bin = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(3.0, 3.0), 0.0)
            var block = (min(gray.cols(), gray.rows()) / 40).coerceAtLeast(15)
            if (block % 2 == 0) block += 1
            Imgproc.adaptiveThreshold(
                gray, bin, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 12.0,
            )
            return matToBitmap(bin)
        } finally {
            rgba.release(); gray.release(); bin.release()
        }
    }

    /** Cinza limpo com ajuste leve de contraste. */
    private fun grayscale(bitmap: Bitmap): Bitmap {
        val rgba = Mat(); val gray = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            gray.convertTo(gray, -1, 1.18, -12.0)
            return matToBitmap(gray)
        } finally {
            rgba.release(); gray.release()
        }
    }

    // ------------------------------------------------------------------ Utilitários

    private fun matToBitmap(mat: Mat): Bitmap {
        val out = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(mat, out)
        return out
    }

    private fun dist(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)

    private fun normalize(rotation: Int) = ((rotation % 360) + 360) % 360

    /** Fallback sem OpenCV: Matrix.setPolyToPoly faz a homografia de 4 pontos. */
    private fun fallbackPerspective(bitmap: Bitmap, px: List<Point>, outW: Int, outH: Int, rotation: Int): Bitmap {
        val src = px.flatMap { listOf(it.x.toFloat(), it.y.toFloat()) }.toFloatArray()
        val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val matrix = Matrix().apply { setPolyToPoly(src, 0, dst, 0, 4) }
        val warped = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(warped).drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        val r = normalize(rotation)
        if (r == 0) return warped
        val rot = Matrix().apply { postRotate(r.toFloat()) }
        val out = Bitmap.createBitmap(warped, 0, 0, outW, outH, rot, true)
        if (out !== warped) warped.recycle()
        return out
    }

    private fun fallbackFilter(bitmap: Bitmap, filterType: FilterType): Bitmap {
        val cm = ColorMatrix()
        when (filterType) {
            FilterType.GRAYSCALE, FilterType.BW_HIGH_CONTRAST -> {
                cm.setSaturation(0f)
                val c = if (filterType == FilterType.BW_HIGH_CONTRAST) 2.2f else 1.15f
                val t = (-0.5f * c + 0.5f) * 255f
                cm.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)))
            }
            FilterType.MAGIC_COLOR, FilterType.CLEAR_DOC -> {
                cm.setSaturation(1.3f)
                cm.postConcat(ColorMatrix(floatArrayOf(1.2f, 0f, 0f, 0f, 10f, 0f, 1.2f, 0f, 0f, 10f, 0f, 0f, 1.2f, 0f, 10f, 0f, 0f, 0f, 1f, 0f)))
            }
            FilterType.ORIGINAL -> return bitmap
        }
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(bitmap, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    private companion object {
        const val TAG = "ImageProcessor"
    }
}
