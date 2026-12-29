package com.carloshardev.fotoorden.data

import android.content.Context
import android.content.IntentSender
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.carloshardev.fotoorden.data.db.DateGroupSummary
import com.carloshardev.fotoorden.data.db.DismissedMergePairEntity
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
import com.carloshardev.fotoorden.ml.ClusterCentroid
import com.carloshardev.fotoorden.ml.FaceClusterer
import com.carloshardev.fotoorden.ml.FaceNode
import com.carloshardev.fotoorden.ml.HybridFaceEmbedder
import com.carloshardev.fotoorden.ml.PhotoAnalysisWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ScanProgressState(
  val isRunning: Boolean = false,
  val phase: String = "",
  val processed: Int = 0,
  val total: Int = 0,
  val errorMessage: String? = null,
)

data class PersonMergeSuggestion(
  val personA: PersonSummary,
  val personB: PersonSummary,
  val similarity: Float,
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

  val mergeSuggestions: Flow<List<PersonMergeSuggestion>> = combine(
    dao.observePersonSummaries(),
    dao.observeAllPersonClusters(),
    dao.observeDismissedMergePairs(),
  ) { summaries, clusters, dismissed ->
    if (summaries.size < 2) return@combine emptyList()
    val summaryById = summaries.associateBy { it.id }
    val centroids = clusters
      .filter { summaryById.containsKey(it.id) }
      .map {
        ClusterCentroid(
          clusterId = it.id,
          embedding = EmbeddingCodec.decode(it.centroidEmbedding),
          faceCount = it.faceCount,
        )
      }
    val dismissedSet = dismissed.map { pair ->
      if (pair.personAId < pair.personBId) pair.personAId to pair.personBId
      else pair.personBId to pair.personAId
    }.toSet()

    FaceClusterer.findMergeSuggestions(
      clusters = centroids,
      dismissedPairs = dismissedSet,
      minSimilarity = 0.44f,
      maxSuggestions = 20,
    ).mapNotNull { pair ->
      val pA = summaryById[pair.personAId] ?: return@mapNotNull null
      val pB = summaryById[pair.personBId] ?: return@mapNotNull null
      PersonMergeSuggestion(personA = pA, personB = pB, similarity = pair.similarity)
    }
  }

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

  suspend fun mergePersons(
    sourcePersonId: Long,
    targetPersonId: Long,
    customName: String? = null,
  ) = withContext(Dispatchers.IO) {
    if (sourcePersonId == targetPersonId) return@withContext
    val allFaces = dao.getFacesByPerson(sourcePersonId) + dao.getFacesByPerson(targetPersonId)
    val vectors = allFaces.map { EmbeddingCodec.decode(it.embedding) }
    val centroid = FaceClusterer.computeCentroid(vectors)

    val sourceCluster = dao.getPersonClusterById(sourcePersonId)
    val targetCluster = dao.getPersonClusterById(targetPersonId)
    val resolvedName = customName?.trim()?.takeIf { it.isNotEmpty() }
      ?: targetCluster?.name?.takeIf { it.isNotBlank() }
      ?: sourceCluster?.name?.takeIf { it.isNotBlank() }

    dao.mergePersons(
      sourcePersonId = sourcePersonId,
      targetPersonId = targetPersonId,
      newCentroid = EmbeddingCodec.encode(centroid),
      newFaceCount = allFaces.size,
      finalName = resolvedName,
    )
  }

  suspend fun mergeMultiplePersons(
    personIds: List<Long>,
    customName: String? = null,
  ): Long? = withContext(Dispatchers.IO) {
    val uniqueIds = personIds.distinct()
    if (uniqueIds.size < 2) return@withContext uniqueIds.firstOrNull()

    val clusters = uniqueIds.mapNotNull { dao.getPersonClusterById(it) }
    if (clusters.size < 2) return@withContext clusters.firstOrNull()?.id

    // Prefer keeping a cluster that already has a user-assigned name, otherwise the largest cluster
    val target = clusters
      .sortedWith(
        compareByDescending<PersonClusterEntity> { !it.name.isNullOrBlank() }
          .thenByDescending { it.faceCount },
      )
      .first()

    val sources = clusters.filter { it.id != target.id }.map { it.id }
    val allFaces = uniqueIds.flatMap { dao.getFacesByPerson(it) }
    val centroid = FaceClusterer.computeCentroid(allFaces.map { EmbeddingCodec.decode(it.embedding) })
    val resolvedName = customName?.trim()?.takeIf { it.isNotEmpty() } ?: target.name

    dao.mergeMultiplePersons(
      sourcePersonIds = sources,
      targetPersonId = target.id,
      newCentroid = EmbeddingCodec.encode(centroid),
      newFaceCount = allFaces.size,
      finalName = resolvedName,
    )
    target.id
  }

  suspend fun dismissMergeSuggestion(personAId: Long, personBId: Long) = withContext(Dispatchers.IO) {
    val first = minOf(personAId, personBId)
    val second = maxOf(personAId, personBId)
    dao.insertDismissedMergePair(DismissedMergePairEntity(personAId = first, personBId = second))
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

    dao.deleteAllDismissedMergePairs()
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
    dao.deleteAllDismissedMergePairs()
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
