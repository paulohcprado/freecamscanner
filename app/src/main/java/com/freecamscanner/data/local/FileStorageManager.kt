package com.freecamscanner.data.local

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * Gerencia os arquivos internos do app em `filesDir/scans/{docId}/`.
 *
 * Para cada pÃ¡gina sÃ£o mantidos dois arquivos (ediÃ§Ã£o nÃ£o destrutiva):
 *  - `raw_x.jpg`  â†’ imagem original normalizada (orientaÃ§Ã£o corrigida, lado maior â‰¤ 2400 px)
 *  - `proc_x.jpg` â†’ resultado com recorte, rotaÃ§Ã£o e filtro aplicados
 */
class FileStorageManager(
    private val scansRoot: File,
    private val exportsRoot: File,
) {
    constructor(context: Context) : this(
        scansRoot = File(context.filesDir, "scans"),
        exportsRoot = File(context.cacheDir, "exports"),
    )

    private val sequence = AtomicLong(System.currentTimeMillis())

    fun documentDir(documentId: Long): File =
        File(scansRoot, documentId.toString()).apply { mkdirs() }

    /** Cria um par (raw, proc) com chave Ãºnica, estÃ¡vel mesmo apÃ³s reordenaÃ§Ã£o de pÃ¡ginas. */
    fun newPageFiles(documentId: Long): PageFiles {
        val key = sequence.incrementAndGet()
        val dir = documentDir(documentId)
        return PageFiles(raw = File(dir, "raw_$key.jpg"), processed = File(dir, "proc_$key.jpg"))
    }

    fun saveJpeg(bitmap: Bitmap, target: File, quality: Int = 92) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.flush()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    fun deleteFiles(vararg paths: String?) {
        paths.filterNotNull().forEach { runCatching { File(it).delete() } }
    }

    fun deleteDocumentDir(documentId: Long): Boolean =
        File(scansRoot, documentId.toString()).deleteRecursively()

    /** DiretÃ³rio limpo para uma nova exportaÃ§Ã£o (compartilhado via FileProvider). */
    fun freshExportDir(): File {
        exportsRoot.mkdirs()
        exportsRoot.listFiles()?.forEach { it.deleteRecursively() }
        return exportsRoot
    }

    fun exportsDir(): File = exportsRoot.apply { mkdirs() }

    data class PageFiles(val raw: File, val processed: File)
}
