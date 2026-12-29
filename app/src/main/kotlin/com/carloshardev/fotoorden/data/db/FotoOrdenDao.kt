package com.carloshardev.fotoorden.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FotoOrdenDao {

  // --- Photos ---

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertPhotosIgnore(photos: List<PhotoEntity>)

  @Query("SELECT mediaStoreId FROM photos")
  suspend fun getAllPhotoIds(): List<Long>

  @Query("SELECT * FROM photos WHERE mediaStoreId = :id")
  suspend fun getPhotoById(id: Long): PhotoEntity?

  @Query("SELECT * FROM photos WHERE analyzedAtMillis IS NULL ORDER BY dateTakenMillis DESC LIMIT :limit")
  suspend fun getUnanalyzedPhotos(limit: Int): List<PhotoEntity>

  @Query("SELECT COUNT(*) FROM photos WHERE analyzedAtMillis IS NULL")
  suspend fun getUnanalyzedCount(): Int

  @Query(
    """
    UPDATE photos SET
      contentUri = :contentUri,
      displayName = :displayName,
      relativePath = :relativePath,
      bucketName = :bucketName,
      dateTakenMillis = :dateTakenMillis,
      year = :year,
      month = :month,
      yearMonthKey = :yearMonthKey,
      sizeBytes = :sizeBytes,
      width = :width,
      height = :height,
      dateModifiedSeconds = :dateModifiedSeconds
    WHERE mediaStoreId = :mediaStoreId
    """,
  )
  suspend fun updatePhotoMetadata(
    mediaStoreId: Long,
    contentUri: String,
    displayName: String,
    relativePath: String,
    bucketName: String,
    dateTakenMillis: Long,
    year: Int,
    month: Int,
    yearMonthKey: String,
    sizeBytes: Long,
    width: Int,
    height: Int,
    dateModifiedSeconds: Long,
  )

  @Query(
    """
    UPDATE photos SET
      analyzedAtMillis = :analyzedAtMillis,
      faceCount = :faceCount,
      hasAnimal = :hasAnimal,
      animalLabels = :animalLabels,
      topLabels = :topLabels,
      isScreenshot = :isScreenshot,
      isDocumentOrReceipt = :isDocumentOrReceipt,
      isBlurry = :isBlurry,
      sharpnessScore = :sharpnessScore,
      reviewCategory = :reviewCategory,
      reviewStatus = :reviewStatus
    WHERE mediaStoreId = :mediaStoreId
    """,
  )
  suspend fun updatePhotoAnalysis(
    mediaStoreId: Long,
    analyzedAtMillis: Long,
    faceCount: Int,
    hasAnimal: Boolean,
    animalLabels: String,
    topLabels: String,
    isScreenshot: Boolean,
    isDocumentOrReceipt: Boolean,
    isBlurry: Boolean,
    sharpnessScore: Float,
    reviewCategory: String,
    reviewStatus: String,
  )

  @Query("UPDATE photos SET relativePath = :relativePath, bucketName = :bucketName WHERE mediaStoreId = :mediaStoreId")
  suspend fun updatePhotoLocation(mediaStoreId: Long, relativePath: String, bucketName: String)

  @Query("UPDATE photos SET reviewStatus = :status WHERE mediaStoreId = :mediaStoreId")
  suspend fun updateReviewStatus(mediaStoreId: Long, status: String)

  @Query("UPDATE photos SET reviewStatus = :status WHERE mediaStoreId IN (:ids)")
  suspend fun updateReviewStatusBatch(ids: List<Long>, status: String)

  @Query("DELETE FROM photos WHERE mediaStoreId IN (:ids)")
  suspend fun deletePhotosByIds(ids: List<Long>)

  @Query(
    """
    UPDATE photos SET
      analyzedAtMillis = NULL,
      faceCount = 0,
      hasAnimal = 0,
      animalLabels = '',
      topLabels = '',
      isDocumentOrReceipt = 0,
      isBlurry = 0,
      sharpnessScore = 0,
      reviewCategory = 'NONE',
      reviewStatus = 'NONE'
    """,
  )
  suspend fun resetAllAnalysis()

  // --- Stats & Views ---

  @Query(
    """
    SELECT
      COUNT(*) AS totalPhotos,
      SUM(CASE WHEN analyzedAtMillis IS NOT NULL THEN 1 ELSE 0 END) AS analyzedPhotos,
      SUM(CASE WHEN faceCount > 0 THEN 1 ELSE 0 END) AS photosWithPeople,
      SUM(CASE WHEN hasAnimal = 1 THEN 1 ELSE 0 END) AS photosWithAnimals,
      SUM(CASE WHEN reviewStatus = 'PENDING' THEN 1 ELSE 0 END) AS reviewPendingCount,
      SUM(CASE WHEN reviewStatus = 'TRASH_QUEUED' THEN 1 ELSE 0 END) AS trashQueuedCount,
      COALESCE(SUM(CASE WHEN reviewStatus = 'TRASH_QUEUED' THEN sizeBytes ELSE 0 END), 0) AS trashQueuedBytes,
      COALESCE(SUM(CASE WHEN reviewStatus = 'PENDING' THEN sizeBytes ELSE 0 END), 0) AS reviewPendingBytes
    FROM photos
    """,
  )
  fun observeLibraryStats(): Flow<LibraryStats>

  @Query(
    """
    SELECT
      yearMonthKey,
      year,
      month,
      COUNT(*) AS photoCount,
      MAX(contentUri) AS coverUri,
      COALESCE(SUM(sizeBytes), 0) AS totalBytes
    FROM photos
    GROUP BY yearMonthKey
    ORDER BY year DESC, month DESC
    """,
  )
  fun observeDateGroups(): Flow<List<DateGroupSummary>>

  @Query("SELECT * FROM photos WHERE yearMonthKey = :yearMonthKey ORDER BY dateTakenMillis DESC")
  fun observePhotosByDateGroup(yearMonthKey: String): Flow<List<PhotoEntity>>

  @Query("SELECT * FROM photos WHERE yearMonthKey = :yearMonthKey ORDER BY dateTakenMillis DESC")
  suspend fun getPhotosByDateGroup(yearMonthKey: String): List<PhotoEntity>

  @Query("SELECT * FROM photos WHERE hasAnimal = 1 ORDER BY dateTakenMillis DESC")
  fun observeAnimalPhotos(): Flow<List<PhotoEntity>>

  @Query(
    """
    SELECT * FROM photos
    WHERE reviewStatus = 'PENDING'
    ORDER BY dateTakenMillis DESC
    """,
  )
  fun observeReviewPendingPhotos(): Flow<List<PhotoEntity>>

  @Query(
    """
    SELECT * FROM photos
    WHERE reviewStatus = 'PENDING' AND reviewCategory = :category
    ORDER BY dateTakenMillis DESC
    """,
  )
  fun observeReviewPendingByCategory(category: String): Flow<List<PhotoEntity>>

  @Query(
    """
    SELECT
      reviewCategory,
      COUNT(*) AS count,
      COALESCE(SUM(sizeBytes), 0) AS totalBytes
    FROM photos
    WHERE reviewStatus = 'PENDING'
    GROUP BY reviewCategory
    ORDER BY count DESC
    """,
  )
  fun observeReviewCategoryCounts(): Flow<List<ReviewCategoryCount>>

  @Query("SELECT * FROM photos WHERE reviewStatus = 'TRASH_QUEUED' ORDER BY dateTakenMillis DESC")
  fun observeTrashQueuedPhotos(): Flow<List<PhotoEntity>>

  @Query("SELECT * FROM photos WHERE reviewStatus = 'TRASH_QUEUED'")
  suspend fun getTrashQueuedPhotos(): List<PhotoEntity>

  // --- Faces & Person Clusters ---

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFaceInstances(faces: List<FaceInstanceEntity>)

  @Query("DELETE FROM face_instances WHERE photoId = :photoId")
  suspend fun deleteFacesForPhoto(photoId: Long)

  @Query("SELECT * FROM face_instances")
  suspend fun getAllFaceInstances(): List<FaceInstanceEntity>

  @Query("SELECT * FROM face_instances WHERE personId = :personId")
  suspend fun getFacesByPerson(personId: Long): List<FaceInstanceEntity>

  @Query("UPDATE face_instances SET personId = :personId WHERE id = :faceId")
  suspend fun assignFaceToPerson(faceId: Long, personId: Long?)

  @Query("UPDATE face_instances SET personId = :targetPersonId WHERE personId = :sourcePersonId")
  suspend fun reassignFaces(sourcePersonId: Long, targetPersonId: Long)

  @Query("DELETE FROM face_instances")
  suspend fun deleteAllFaceInstances()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPersonCluster(cluster: PersonClusterEntity): Long

  @Update
  suspend fun updatePersonCluster(cluster: PersonClusterEntity)

  @Query("SELECT * FROM person_clusters")
  suspend fun getAllPersonClusters(): List<PersonClusterEntity>

  @Query("SELECT * FROM person_clusters")
  fun observeAllPersonClusters(): Flow<List<PersonClusterEntity>>

  @Query("SELECT * FROM person_clusters WHERE id = :personId")
  suspend fun getPersonClusterById(personId: Long): PersonClusterEntity?

  @Query("UPDATE person_clusters SET name = :name WHERE id = :personId")
  suspend fun renamePerson(personId: Long, name: String)

  @Query("UPDATE person_clusters SET physicalFolderName = :folderName WHERE id = :personId")
  suspend fun updatePersonPhysicalFolder(personId: Long, folderName: String)

  @Query("DELETE FROM person_clusters WHERE id = :personId")
  suspend fun deletePersonCluster(personId: Long)

  @Query("DELETE FROM person_clusters")
  suspend fun deleteAllPersonClusters()

  @Query(
    """
    DELETE FROM person_clusters
    WHERE id NOT IN (SELECT DISTINCT personId FROM face_instances WHERE personId IS NOT NULL)
    """,
  )
  suspend fun deleteEmptyPersonClusters()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDismissedMergePair(pair: DismissedMergePairEntity)

  @Query("SELECT * FROM dismissed_merge_pairs")
  fun observeDismissedMergePairs(): Flow<List<DismissedMergePairEntity>>

  @Query("DELETE FROM dismissed_merge_pairs WHERE personAId = :personId OR personBId = :personId")
  suspend fun deleteDismissedPairsForPerson(personId: Long)

  @Query("DELETE FROM dismissed_merge_pairs")
  suspend fun deleteAllDismissedMergePairs()

  @Query(
    """
    SELECT
      pc.id AS id,
      pc.name AS name,
      pc.coverPhotoUri AS coverPhotoUri,
      pc.coverFacePath AS coverFacePath,
      pc.physicalFolderName AS physicalFolderName,
      COUNT(DISTINCT fi.photoId) AS photoCount,
      COUNT(fi.id) AS faceCount
    FROM person_clusters pc
    INNER JOIN face_instances fi ON fi.personId = pc.id
    INNER JOIN photos p ON p.mediaStoreId = fi.photoId
    GROUP BY pc.id
    ORDER BY photoCount DESC, pc.id ASC
    """,
  )
  fun observePersonSummaries(): Flow<List<PersonSummary>>

  @Query(
    """
    SELECT DISTINCT p.* FROM photos p
    INNER JOIN face_instances fi ON fi.photoId = p.mediaStoreId
    WHERE fi.personId = :personId
    ORDER BY p.dateTakenMillis DESC
    """,
  )
  fun observePhotosByPerson(personId: Long): Flow<List<PhotoEntity>>

  @Query(
    """
    SELECT DISTINCT p.* FROM photos p
    INNER JOIN face_instances fi ON fi.photoId = p.mediaStoreId
    WHERE fi.personId = :personId
    ORDER BY p.dateTakenMillis DESC
    """,
  )
  suspend fun getPhotosByPerson(personId: Long): List<PhotoEntity>

  @Transaction
  suspend fun mergePersons(
    sourcePersonId: Long,
    targetPersonId: Long,
    newCentroid: ByteArray,
    newFaceCount: Int,
    finalName: String? = null,
  ) {
    if (sourcePersonId == targetPersonId) return
    reassignFaces(sourcePersonId = sourcePersonId, targetPersonId = targetPersonId)
    val target = getPersonClusterById(targetPersonId)
    if (target != null) {
      updatePersonCluster(
        target.copy(
          name = finalName?.takeIf { it.isNotBlank() } ?: target.name,
          centroidEmbedding = newCentroid,
          faceCount = newFaceCount,
        ),
      )
    }
    deleteDismissedPairsForPerson(sourcePersonId)
    deletePersonCluster(sourcePersonId)
  }

  @Transaction
  suspend fun mergeMultiplePersons(
    sourcePersonIds: List<Long>,
    targetPersonId: Long,
    newCentroid: ByteArray,
    newFaceCount: Int,
    finalName: String? = null,
  ) {
    for (srcId in sourcePersonIds) {
      if (srcId == targetPersonId) continue
      reassignFaces(sourcePersonId = srcId, targetPersonId = targetPersonId)
      deleteDismissedPairsForPerson(srcId)
      deletePersonCluster(srcId)
    }
    val target = getPersonClusterById(targetPersonId)
    if (target != null) {
      updatePersonCluster(
        target.copy(
          name = finalName?.takeIf { it.isNotBlank() } ?: target.name,
          centroidEmbedding = newCentroid,
          faceCount = newFaceCount,
        ),
      )
    }
  }
}
