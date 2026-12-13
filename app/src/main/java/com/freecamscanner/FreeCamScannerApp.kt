package com.freecamscanner

import android.app.Application
import android.content.Context
import com.freecamscanner.data.local.AppDatabase
import com.freecamscanner.data.local.FileStorageManager
import com.freecamscanner.data.local.RoomTransactionRunner
import com.freecamscanner.data.repository.DocumentRepository
import com.freecamscanner.domain.export.DocumentExporter
import com.freecamscanner.domain.scan.ScanPipeline
import com.freecamscanner.vision.DocumentEdgeDetector
import com.freecamscanner.vision.ImageProcessor
import com.freecamscanner.vision.OpenCvInitializer

class FreeCamScannerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        OpenCvInitializer.initialize()
        container = AppContainer(this)
    }
}

/** InjeÃ§Ã£o de dependÃªncias manual (sem frameworks), simples e offline. */
class AppContainer(context: Context) {
    private val database = AppDatabase.build(context)
    val storage = FileStorageManager(context)
    val repository = DocumentRepository(database.documentDao(), storage, RoomTransactionRunner(database))
    val pipeline = ScanPipeline(context, repository, storage, DocumentEdgeDetector(), ImageProcessor())
    val exporter = DocumentExporter()
}

val Context.appContainer: AppContainer
    get() = (applicationContext as FreeCamScannerApp).container
