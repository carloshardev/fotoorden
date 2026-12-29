package com.carloshardev.fotoorden.data

import android.content.Context
import android.content.IntentSender
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.carloshardev.fotoorden.data.db.DateGroupSummary
import com.carloshardev.fotoorden.data.db.EmbeddingCodec
import com.carloshardev.fotoorden.data.db.FotoOrdenDao
import com.carloshardev.fotoorden.data.db.FotoOrdenDatabase
import com.carloshardev.fotoorden.data.db.LibraryStats
import com.carloshardev.fotoorden.data.db.PersonClusterEntity
import com.carloshardev.fotoorden.data.db.PersonSummary
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.carloshardev.fotoorden.data.db.ReviewCategory
import com.carloshardev.fotoorden.data.db.ReviewCategoryCount
import com.carloshardev.fotoorden.data.db.ReviewStatus
import com.carloshardev.fotoorden.data.media.MediaStoreScanner
import com.carloshardev.fotoorden.data.media.PhysicalFolderOrganizer
import com.carloshardev.fotoorden.data.media.PhysicalMoveResult
import com.carloshardev.fotoorden.ml.FaceClusterer
import com.carloshardev.fotoorden.ml.FaceNode
import com.carloshardev.fotoorden.ml.HybridFaceEmbedder
import com.carloshardev.fotoorden.ml.PhotoAnalysisWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ScanProgressState(
  val isRunning: Boolean = false,
  val phase: String = "",
  val processed: Int = 0,
  val total: Int = 0,
  val errorMessage: String? = null,
)

class FotoOrdenRepository(context: Context) {

  private val appContext = context.applicationContext
  private val db = FotoOrdenDatabase.getInstance(appContext)
  private val dao: FotoOrdenDao = db.fotoOrdenDao()
  private val scanner = MediaStoreScanner(appContext, dao)
  private val organizer = PhysicalFolderOrganizer(appContext, dao)
  private val workManager = WorkManager.getInstance(appContext)

  val engineInfo: Pair<String, Float> by lazy {
    HybridFaceEmbedder(appContext).use { embedder ->
      embedder.engineName to embedder.recommendedThreshold
    }
  }

  val libraryStats: Flow<LibraryStats> = dao.observeLibraryStats()
  val personSummaries: Flow<List<PersonSummary>> = dao.observePersonSummaries()
  val dateGroups: Flow<List<DateGroupSummary>> = dao.observeDateGroups()
  val animalPhotos: Flow<List<PhotoEntity>> = dao.observeAnimalPhotos()
  val reviewCategoryCounts: Flow<List<ReviewCategoryCount>> = dao.observeReviewCategoryCounts()
  val trashQueuedPhotos: Flow<List<PhotoEntity>> = dao.observeTrashQueuedPhotos()

  val scanProgress: Flow<ScanProgressState> = workManager
    .getWorkInfosForUniqueWorkFlow(PhotoAnalysisWorker.UNIQUE_WORK_NAME)
    .map { infos ->
      val info = infos.firstOrNull() ?: return@map ScanProgressState()
      when (info.state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING -> ScanProgressState(
          isRunning = true,
          phase = info.progress.getString(PhotoAnalysisWorker.KEY_PHASE)
            ?: "Preparando análisis...",
          processed = info.progress.getInt(PhotoAnalysisWorker.KEY_PROCESSED, 0),
          total = info.progress.getInt(PhotoAnalysisWorker.KEY_TOTAL, 0),
        )
        WorkInfo.State.FAILED -> ScanProgressState(
          isRunning = false,
          errorMessage = info.outputData.getString(PhotoAnalysisWorker.KEY_ERROR)
            ?: "Error durante el análisis",
        )
        else -> ScanProgressState(isRunning = false)
      }
    }

  fun observePhotosByPerson(personId: Long): Flow<List<PhotoEntity>> =
    dao.observePhotosByPerson(personId)

  fun observePhotosByDateGroup(yearMonthKey: String): Flow<List<PhotoEntity>> =
    dao.observePhotosByDateGroup(yearMonthKey)

  fun observeReviewPendingPhotos(category: ReviewCategory?): Flow<List<PhotoEntity>> {
    return if (category == null) {
      dao.observeReviewPendingPhotos()
    } else {
      dao.observeReviewPendingByCategory(category.name)
    }
  }

  fun startGalleryScan(similarityThreshold: Float = engineInfo.second) {
    val request = OneTimeWorkRequestBuilder<PhotoAnalysisWorker>()
      .setInputData(workDataOf(PhotoAnalysisWorker.KEY_THRESHOLD to similarityThreshold))
      .build()

    workManager.enqueueUniqueWork(
      PhotoAnalysisWorker.UNIQUE_WORK_NAME,
      ExistingWorkPolicy.KEEP,
      request,
    )
  }

  fun cancelGalleryScan() {
    workManager.cancelUniqueWork(PhotoAnalysisWorker.UNIQUE_WORK_NAME)
  }

  suspend fun syncGalleryMetadataOnly() {
    scanner.syncGallery()
  }

  suspend fun renamePerson(personId: Long, newName: String) {
    val trimmed = newName.trim()
    if (trimmed.isNotEmpty()) {
      dao.renamePerson(personId, trimmed)
    }
  }

  suspend fun mergePersons(sourcePersonId: Long, targetPersonId: Long) = withContext(Dispatchers.IO) {
    if (sourcePersonId == targetPersonId) return@withContext
    val allFaces = dao.getFacesByPerson(sourcePersonId) + dao.getFacesByPerson(targetPersonId)
    val vectors = allFaces.map { EmbeddingCodec.decode(it.embedding) }
    val centroid = FaceClusterer.computeCentroid(vectors)
    dao.mergePersons(
      sourcePersonId = sourcePersonId,
      targetPersonId = targetPersonId,
      newCentroid = EmbeddingCodec.encode(centroid),
      newFaceCount = allFaces.size,
    )
  }

  suspend fun reclusterAllFaces(threshold: Float): Int = withContext(Dispatchers.IO) {
    val allFaces = dao.getAllFaceInstances()
    if (allFaces.isEmpty()) return@withContext 0

    val nodes = allFaces.map {
      FaceNode(
        faceId = it.id,
        photoId = it.photoId,
        embedding = EmbeddingCodec.decode(it.embedding),
      )
    }
    val grouped = FaceClusterer.clusterAll(nodes, threshold)
    val faceById = allFaces.associateBy { it.id }

    dao.deleteAllPersonClusters()

    for (group in grouped) {
      val firstFace = group.faceIds.firstOrNull()?.let { faceById[it] }
      val coverPhoto = firstFace?.let { dao.getPhotoById(it.photoId) }
      val clusterId = dao.insertPersonCluster(
        PersonClusterEntity(
          name = null,
          coverPhotoUri = coverPhoto?.contentUri,
          coverFacePath = firstFace?.cropPath,
          centroidEmbedding = EmbeddingCodec.encode(group.centroid),
          faceCount = group.faceIds.size,
        ),
      )
      for (faceId in group.faceIds) {
        dao.assignFaceToPerson(faceId, clusterId)
      }
    }
    grouped.size
  }

  suspend fun resetAndRescan(similarityThreshold: Float) = withContext(Dispatchers.IO) {
    dao.deleteAllFaceInstances()
    dao.deleteAllPersonClusters()
    dao.resetAllAnalysis()
    startGalleryScan(similarityThreshold)
  }

  suspend fun markPhotoKeep(photoId: Long) {
    dao.updateReviewStatus(photoId, ReviewStatus.KEPT.name)
  }

  suspend fun queuePhotoForTrash(photoId: Long) {
    dao.updateReviewStatus(photoId, ReviewStatus.TRASH_QUEUED.name)
  }

  suspend fun queuePhotosForTrash(photoIds: List<Long>) {
    if (photoIds.isNotEmpty()) {
      dao.updateReviewStatusBatch(photoIds, ReviewStatus.TRASH_QUEUED.name)
    }
  }

  suspend fun restoreToPendingReview(photoId: Long) {
    dao.updateReviewStatus(photoId, ReviewStatus.PENDING.name)
  }

  suspend fun clearTrashQueue() {
    val queued = dao.getTrashQueuedPhotos()
    if (queued.isNotEmpty()) {
      dao.updateReviewStatusBatch(queued.map { it.mediaStoreId }, ReviewStatus.PENDING.name)
    }
  }

  suspend fun getPhotosForPerson(personId: Long): List<PhotoEntity> = dao.getPhotosByPerson(personId)

  suspend fun getPhotosForDateGroup(yearMonthKey: String): List<PhotoEntity> =
    dao.getPhotosByDateGroup(yearMonthKey)

  suspend fun getTrashQueuedPhotos(): List<PhotoEntity> = dao.getTrashQueuedPhotos()

  fun buildWriteRequestIntentSender(photos: List<PhotoEntity>): IntentSender? =
    organizer.buildWriteRequestIntentSender(photos)

  fun buildTrashRequestIntentSender(photos: List<PhotoEntity>): IntentSender? =
    organizer.buildTrashRequestIntentSender(photos)

  suspend fun movePhotosPhysically(
    photos: List<PhotoEntity>,
    relativeSubfolder: String,
    personIdToRecord: Long? = null,
  ): PhysicalMoveResult {
    val result = organizer.movePhotosPhysically(photos, relativeSubfolder)
    if (personIdToRecord != null && !result.fallbackToVirtualAlbum) {
      dao.updatePersonPhysicalFolder(personIdToRecord, result.targetFolder)
    }
    return result
  }

  suspend fun onSystemTrashConfirmed(photoIds: List<Long>) = withContext(Dispatchers.IO) {
    if (photoIds.isNotEmpty()) {
      photoIds.chunked(500).forEach { chunk ->
        dao.deletePhotosByIds(chunk)
      }
      dao.deleteEmptyPersonClusters()
    }
  }

  suspend fun deleteLegacyApi29(photos: List<PhotoEntity>): Int =
    organizer.deleteLegacyApi29(photos)
}
