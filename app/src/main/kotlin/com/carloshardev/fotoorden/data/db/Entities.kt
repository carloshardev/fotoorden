package com.carloshardev.fotoorden.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class ReviewCategory(val labelEs: String) {
  NONE("Normal"),
  SCREENSHOT("Capturas de pantalla"),
  DOCUMENT("Documentos y tickets"),
  BLURRY("Borrosas"),
  OTHER_NON_LIVING("Sin personas ni animales"),
}

enum class ReviewStatus {
  NONE,
  PENDING,
  KEPT,
  TRASH_QUEUED,
}

@Entity(
  tableName = "photos",
  indices = [
    Index(value = ["yearMonthKey"]),
    Index(value = ["reviewStatus", "reviewCategory"]),
    Index(value = ["analyzedAtMillis"]),
    Index(value = ["hasAnimal"]),
  ],
)
data class PhotoEntity(
  @PrimaryKey val mediaStoreId: Long,
  val contentUri: String,
  val displayName: String,
  val relativePath: String,
  val bucketName: String,
  val dateTakenMillis: Long,
  val year: Int,
  val month: Int,
  val yearMonthKey: String,
  val sizeBytes: Long,
  val width: Int,
  val height: Int,
  val dateModifiedSeconds: Long,
  val analyzedAtMillis: Long? = null,
  val faceCount: Int = 0,
  val hasAnimal: Boolean = false,
  val animalLabels: String = "",
  val topLabels: String = "",
  val isScreenshot: Boolean = false,
  val isDocumentOrReceipt: Boolean = false,
  val isBlurry: Boolean = false,
  val sharpnessScore: Float = 0f,
  val reviewCategory: String = ReviewCategory.NONE.name,
  val reviewStatus: String = ReviewStatus.NONE.name,
)

@Entity(tableName = "person_clusters")
data class PersonClusterEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String? = null,
  val coverPhotoUri: String? = null,
  val coverFacePath: String? = null,
  val centroidEmbedding: ByteArray,
  val faceCount: Int = 0,
  val physicalFolderName: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  val displayName: String
    get() = name?.takeIf { it.isNotBlank() } ?: "Persona #$id"

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is PersonClusterEntity) return false
    return id == other.id &&
      name == other.name &&
      coverPhotoUri == other.coverPhotoUri &&
      coverFacePath == other.coverFacePath &&
      centroidEmbedding.contentEquals(other.centroidEmbedding) &&
      faceCount == other.faceCount &&
      physicalFolderName == other.physicalFolderName &&
      createdAtMillis == other.createdAtMillis
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + (name?.hashCode() ?: 0)
    result = 31 * result + (coverPhotoUri?.hashCode() ?: 0)
    result = 31 * result + (coverFacePath?.hashCode() ?: 0)
    result = 31 * result + centroidEmbedding.contentHashCode()
    result = 31 * result + faceCount
    result = 31 * result + (physicalFolderName?.hashCode() ?: 0)
    result = 31 * result + createdAtMillis.hashCode()
    return result
  }
}

@Entity(
  tableName = "face_instances",
  foreignKeys = [
    ForeignKey(
      entity = PhotoEntity::class,
      parentColumns = ["mediaStoreId"],
      childColumns = ["photoId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = PersonClusterEntity::class,
      parentColumns = ["id"],
      childColumns = ["personId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["photoId"]),
    Index(value = ["personId"]),
  ],
)
data class FaceInstanceEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val photoId: Long,
  val personId: Long? = null,
  val embedding: ByteArray,
  val cropPath: String? = null,
  val left: Int,
  val top: Int,
  val right: Int,
  val bottom: Int,
  val confidence: Float = 1f,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is FaceInstanceEntity) return false
    return id == other.id &&
      photoId == other.photoId &&
      personId == other.personId &&
      embedding.contentEquals(other.embedding) &&
      cropPath == other.cropPath &&
      left == other.left &&
      top == other.top &&
      right == other.right &&
      bottom == other.bottom &&
      confidence == other.confidence
  }

  override fun hashCode(): Int {
    var result = id.hashCode()
    result = 31 * result + photoId.hashCode()
    result = 31 * result + (personId?.hashCode() ?: 0)
    result = 31 * result + embedding.contentHashCode()
    result = 31 * result + (cropPath?.hashCode() ?: 0)
    result = 31 * result + left
    result = 31 * result + top
    result = 31 * result + right
    result = 31 * result + bottom
    result = 31 * result + confidence.hashCode()
    return result
  }
}

@Entity(
  tableName = "dismissed_merge_pairs",
  primaryKeys = ["personAId", "personBId"],
)
data class DismissedMergePairEntity(
  val personAId: Long,
  val personBId: Long,
  val dismissedAtMillis: Long = System.currentTimeMillis(),
)

data class DateGroupSummary(
  val yearMonthKey: String,
  val year: Int,
  val month: Int,
  val photoCount: Int,
  val coverUri: String,
  val totalBytes: Long,
)

data class PersonSummary(
  val id: Long,
  val name: String?,
  val coverPhotoUri: String?,
  val coverFacePath: String?,
  val physicalFolderName: String?,
  val photoCount: Int,
  val faceCount: Int,
) {
  val displayName: String
    get() = name?.takeIf { it.isNotBlank() } ?: "Persona #$id"
}

data class ReviewCategoryCount(
  val reviewCategory: String,
  val count: Int,
  val totalBytes: Long,
)

data class LibraryStats(
  val totalPhotos: Int = 0,
  val analyzedPhotos: Int = 0,
  val photosWithPeople: Int = 0,
  val photosWithAnimals: Int = 0,
  val reviewPendingCount: Int = 0,
  val trashQueuedCount: Int = 0,
  val trashQueuedBytes: Long = 0L,
  val reviewPendingBytes: Long = 0L,
)

object EmbeddingCodec {
  fun encode(vector: FloatArray): ByteArray {
    val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (v in vector) {
      buffer.putFloat(v)
    }
    return buffer.array()
  }

  fun decode(bytes: ByteArray): FloatArray {
    if (bytes.isEmpty() || bytes.size % 4 != 0) return FloatArray(0)
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val result = FloatArray(bytes.size / 4)
    for (i in result.indices) {
      result[i] = buffer.getFloat()
    }
    return result
  }
}
