package com.carloshardev.fotoorden.ml

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.carloshardev.fotoorden.data.db.FotoOrdenDatabase
import com.carloshardev.fotoorden.data.media.MediaStoreScanner

class PhotoAnalysisWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val dao = FotoOrdenDatabase.getInstance(applicationContext).fotoOrdenDao()
    val scanner = MediaStoreScanner(applicationContext, dao)
    val embedder = HybridFaceEmbedder(applicationContext)
    val analyzer = PhotoAnalyzer(applicationContext, dao, embedder)

    val customThreshold = inputData.getFloat(KEY_THRESHOLD, embedder.recommendedThreshold)

    return try {
      setProgress(
        workDataOf(
          KEY_PHASE to "Sincronizando galería...",
          KEY_PROCESSED to 0,
          KEY_TOTAL to 0,
        ),
      )

      scanner.syncGallery()
      val totalToAnalyze = dao.getUnanalyzedCount()

      if (totalToAnalyze == 0) {
        return Result.success(
          workDataOf(
            KEY_PROCESSED to 0,
            KEY_TOTAL to 0,
          ),
        )
      }

      var processed = 0
      while (!isStopped) {
        val batch = dao.getUnanalyzedPhotos(limit = 15)
        if (batch.isEmpty()) break

        for (photo in batch) {
          if (isStopped) break
          analyzer.analyzePhoto(photo, similarityThreshold = customThreshold)
          processed++
          setProgress(
            workDataOf(
              KEY_PHASE to "Analizando caras y contenido...",
              KEY_PROCESSED to processed,
              KEY_TOTAL to totalToAnalyze,
            ),
          )
        }
      }

      Result.success(
        workDataOf(
          KEY_PROCESSED to processed,
          KEY_TOTAL to totalToAnalyze,
        ),
      )
    } catch (t: Throwable) {
      Result.failure(workDataOf(KEY_ERROR to (t.message ?: "Error al analizar fotos")))
    } finally {
      analyzer.close()
    }
  }

  companion object {
    const val UNIQUE_WORK_NAME = "fotoorden_photo_analysis"
    const val KEY_PHASE = "phase"
    const val KEY_PROCESSED = "processed"
    const val KEY_TOTAL = "total"
    const val KEY_THRESHOLD = "threshold"
    const val KEY_ERROR = "error"
  }
}
