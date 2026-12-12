package com.pcestari.freecamscanner.vision

import android.util.Log
import org.opencv.android.OpenCVLoader

/**
 * Inicializa as bibliotecas nativas do OpenCV uma única vez (chamado na Application).
 * Em caso de falha o app continua funcionando com o caminho de fallback em Kotlin puro.
 */
object OpenCvInitializer {
    private const val TAG = "OpenCvInitializer"

    @Volatile
    var isReady: Boolean = false
        private set

    @Synchronized
    fun initialize(): Boolean {
        if (isReady) return true
        isReady = try {
            OpenCVLoader.initLocal()
        } catch (t: Throwable) {
            Log.w(TAG, "initLocal falhou, tentando loadLibrary", t)
            false
        }
        if (!isReady) {
            isReady = try {
                System.loadLibrary("opencv_java4")
                true
            } catch (t: Throwable) {
                Log.e(TAG, "OpenCV indisponível – usando fallback sem visão computacional", t)
                false
            }
        }
        Log.i(TAG, "OpenCV pronto = $isReady")
        return isReady
    }
}
