package com.carloshardev.fotoorden.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.carloshardev.fotoorden.data.db.EmbeddingCodec
import com.carloshardev.fotoorden.data.db.FaceInstanceEntity
import com.carloshardev.fotoorden.data.db.FotoOrdenDao
import com.carloshardev.fotoorden.data.db.PersonClusterEntity
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class PhotoAnalyzer(
  private val context: Context,
  private val dao: FotoOrdenDao,
  val faceEmbedder: FaceEmbedder,
) : Closeable {

  private val faceDetector = FaceDetection.getClient(
    FaceDetectorOptions.Builder()
      .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
      .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
      .setMinFaceSize(0.08f)
      .build(),
  )

  private val imageLabeler = ImageLabeling.getClient(
    ImageLabelerOptions.Builder()
      .setConfidenceThreshold(0.50f)
      .build(),
  )

  private val faceCropDir: File by lazy {
    File(context.filesDir, "face_crops").apply { mkdirs() }
  }

  suspend fun analyzePhoto(
    photo: PhotoEntity,
    similarityThreshold: Float = faceEmbedder.recommendedThreshold,
  ): Boolean = withContext(Dispatchers.IO) {
    val bitmap = loadOrientedBitmap(Uri.parse(photo.contentUri), maxDim = 1024)
      ?: return@withContext false

    try {
      val inputImage = InputImage.fromBitmap(bitmap, 0)

      val faces = runCatching { faceDetector.process(inputImage).await() }
        .getOrDefault(emptyList())

      val rawLabels = runCatching { imageLabeler.process(inputImage).await() }
        .getOrDefault(emptyList())

      val labelHits = rawLabels.map { LabelHit(text = it.text, confidence = it.confidence) }
      val sharpness = AnimalAndContentClassifier.computeSharpnessScore(bitmap)

      val classification = AnimalAndContentClassifier.classify(
        faceCount = faces.size,
        labels = labelHits,
        isScreenshot = photo.isScreenshot,
        sharpnessScore = sharpness,
      )

      // Process and cluster detected faces incrementally
      dao.deleteFacesForPhoto(photo.mediaStoreId)
      if (faces.isNotEmpty()) {
        val existingClusters = dao.getAllPersonClusters().toMutableList()
        val faceEntities = ArrayList<FaceInstanceEntity>(faces.size)

        faces.forEachIndexed { index, face ->
          val cropped = cropAlignedFace(bitmap, face)
          if (cropped != null) {
            try {
              val embedding = faceEmbedder.embed(cropped)
              val cropPath = saveFaceAvatar(photo.mediaStoreId, index, cropped)

              val centroids = existingClusters.map {
                ClusterCentroid(
                  clusterId = it.id,
                  embedding = EmbeddingCodec.decode(it.centroidEmbedding),
                  faceCount = it.faceCount,
                )
              }

              val bestMatch = FaceClusterer.findBestCluster(
                embedding = embedding,
                clusters = centroids,
                threshold = similarityThreshold,
              )

              val assignedPersonId = if (bestMatch != null) {
                val matchedIdx = existingClusters.indexOfFirst { it.id == bestMatch.clusterId }
                if (matchedIdx >= 0) {
                  val current = existingClusters[matchedIdx]
                  val updatedCentroid = FaceClusterer.updateRunningCentroid(
                    currentCentroid = EmbeddingCodec.decode(current.centroidEmbedding),
                    currentCount = current.faceCount,
                    newEmbedding = embedding,
                  )
                  val updatedCluster = current.copy(
                    centroidEmbedding = EmbeddingCodec.encode(updatedCentroid),
                    faceCount = current.faceCount + 1,
                    coverFacePath = current.coverFacePath ?: cropPath,
                    coverPhotoUri = current.coverPhotoUri ?: photo.contentUri,
                  )
                  dao.updatePersonCluster(updatedCluster)
                  existingClusters[matchedIdx] = updatedCluster
                }
                bestMatch.clusterId
              } else {
                val newCluster = PersonClusterEntity(
                  name = null,
                  coverPhotoUri = photo.contentUri,
                  coverFacePath = cropPath,
                  centroidEmbedding = EmbeddingCodec.encode(embedding),
                  faceCount = 1,
                )
                val insertedId = dao.insertPersonCluster(newCluster)
                existingClusters.add(newCluster.copy(id = insertedId))
                insertedId
              }

              val box = face.boundingBox
              faceEntities.add(
                FaceInstanceEntity(
                  photoId = photo.mediaStoreId,
                  personId = assignedPersonId,
                  embedding = EmbeddingCodec.encode(embedding),
                  cropPath = cropPath,
                  left = box.left,
                  top = box.top,
                  right = box.right,
                  bottom = box.bottom,
                  confidence = 1f,
                ),
              )
            } finally {
              cropped.recycle()
            }
          }
        }

        if (faceEntities.isNotEmpty()) {
          dao.insertFaceInstances(faceEntities)
        }
      }

      val topLabelsStr = labelHits
        .sortedByDescending { it.confidence }
        .take(5)
        .joinToString(", ") { it.text }

      dao.updatePhotoAnalysis(
        mediaStoreId = photo.mediaStoreId,
        analyzedAtMillis = System.currentTimeMillis(),
        faceCount = faces.size,
        hasAnimal = classification.hasAnimal,
        animalLabels = classification.animalLabels.joinToString(", "),
        topLabels = topLabelsStr,
        isScreenshot = photo.isScreenshot,
        isDocumentOrReceipt = classification.isDocumentOrReceipt,
        isBlurry = classification.isBlurry,
        sharpnessScore = classification.sharpnessScore,
        reviewCategory = classification.reviewCategory.name,
        reviewStatus = classification.reviewStatus.name,
      )

      true
    } finally {
      bitmap.recycle()
    }
  }

  private fun cropAlignedFace(source: Bitmap, face: Face): Bitmap? {
    val box: Rect = face.boundingBox
    if (box.width() < 20 || box.height() < 20) return null

    // Tighter 16% padding reduces background noise and boosts MobileFaceNet cosine similarity
    val padX = (box.width() * 0.16f).toInt()
    val padY = (box.height() * 0.16f).toInt()
    val left = (box.left - padX).coerceIn(0, source.width - 1)
    val top = (box.top - padY).coerceIn(0, source.height - 1)
    val right = (box.right + padX).coerceIn(left + 1, source.width)
    val bottom = (box.bottom + padY).coerceIn(top + 1, source.height)
    val width = right - left
    val height = bottom - top
    if (width < 16 || height < 16) return null

    val rawCrop = Bitmap.createBitmap(source, left, top, width, height)

    // Prefer exact eye-to-eye landmark angle when both eyes are detected; fallback to headEulerAngleZ
    val leftEye = face.getLandmark(com.google.mlkit.vision.face.FaceLandmark.LEFT_EYE)?.position
    val rightEye = face.getLandmark(com.google.mlkit.vision.face.FaceLandmark.RIGHT_EYE)?.position
    val rollCorrectionDegrees = if (leftEye != null && rightEye != null) {
      val dx = (rightEye.x - leftEye.x).toDouble()
      val dy = (rightEye.y - leftEye.y).toDouble()
      if (abs(dx) > 4.0) {
        (-Math.toDegrees(kotlin.math.atan2(dy, dx))).toFloat()
      } else {
        face.headEulerAngleZ
      }
    } else {
      face.headEulerAngleZ
    }

    val aligned = if (abs(rollCorrectionDegrees) > 2.5f && abs(rollCorrectionDegrees) < 48f) {
      val matrix = Matrix().apply { postRotate(rollCorrectionDegrees) }
      val rotated = Bitmap.createBitmap(rawCrop, 0, 0, rawCrop.width, rawCrop.height, matrix, true)
      if (rotated !== rawCrop) rawCrop.recycle()
      rotated
    } else {
      rawCrop
    }

    val finalCrop = Bitmap.createScaledBitmap(aligned, 160, 160, true)
    if (finalCrop !== aligned) {
      aligned.recycle()
    }
    return finalCrop
  }

  private fun saveFaceAvatar(photoId: Long, faceIndex: Int, bitmap: Bitmap): String? {
    return runCatching {
      val file = File(faceCropDir, "face_${photoId}_${faceIndex}.jpg")
      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
      }
      file.absolutePath
    }.getOrNull()
  }

  private fun loadOrientedBitmap(uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

      var sampleSize = 1
      val largest = max(bounds.outWidth, bounds.outHeight)
      while (largest / sampleSize > maxDim * 2) {
        sampleSize *= 2
      }

      val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null

      val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      } ?: ExifInterface.ORIENTATION_NORMAL

      val matrix = orientationToMatrix(orientation)
      val oriented = if (!matrix.isIdentity) {
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
      } else {
        decoded
      }

      val curMax = max(oriented.width, oriented.height)
      if (curMax > maxDim) {
        val scale = maxDim.toFloat() / curMax.toFloat()
        val w = max(1, (oriented.width * scale).toInt())
        val h = max(1, (oriented.height * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(oriented, w, h, true)
        if (scaled !== oriented) oriented.recycle()
        scaled
      } else {
        oriented
      }
    }.getOrNull()
  }

  private fun orientationToMatrix(orientation: Int): Matrix {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.postScale(-1f, 1f)
      }
    }
    return matrix
  }

  override fun close() {
    faceDetector.close()
    imageLabeler.close()
    faceEmbedder.close()
  }
}
