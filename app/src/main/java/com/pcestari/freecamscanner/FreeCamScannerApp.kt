package com.pcestari.freecamscanner

import android.app.Application
import android.content.Context
import com.pcestari.freecamscanner.data.local.AppDatabase
import com.pcestari.freecamscanner.data.local.FileStorageManager
import com.pcestari.freecamscanner.data.local.RoomTransactionRunner
import com.pcestari.freecamscanner.data.repository.DocumentRepository
import com.pcestari.freecamscanner.domain.export.DocumentExporter
import com.pcestari.freecamscanner.domain.scan.ScanPipeline
import com.pcestari.freecamscanner.vision.DocumentEdgeDetector
import com.pcestari.freecamscanner.vision.ImageProcessor
import com.pcestari.freecamscanner.vision.OpenCvInitializer

class FreeCamScannerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        OpenCvInitializer.initialize()
        container = AppContainer(this)
    }
}

/** Injeção de dependências manual (sem frameworks), simples e offline. */
class AppContainer(context: Context) {
    private val database = AppDatabase.build(context)
    val storage = FileStorageManager(context)
    val repository = DocumentRepository(database.documentDao(), storage, RoomTransactionRunner(database))
    val pipeline = ScanPipeline(context, repository, storage, DocumentEdgeDetector(), ImageProcessor())
    val exporter = DocumentExporter()
}

val Context.appContainer: AppContainer
    get() = (applicationContext as FreeCamScannerApp).container
