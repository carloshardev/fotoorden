package com.carloshardev.fotoorden.data.media

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.carloshardev.fotoorden.data.db.FotoOrdenDao
import com.carloshardev.fotoorden.data.db.PhotoEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer

data class PhysicalMoveResult(
  val targetFolder: String,
  val movedCount: Int,
  val alreadyInFolderCount: Int,
  val failedCount: Int,
  val fallbackToVirtualAlbum: Boolean,
  val message: String,
)

/**
 * Organizes photos physically on disk using Android Scoped Storage (MediaStore RELATIVE_PATH)
 * when the device grants batch write access (Android 11+ via createWriteRequest), and falls back
 * gracefully to virtual albums inside the app if the OS or user denies physical relocation.
 */
class PhysicalFolderOrganizer(
  private val context: Context,
  private val dao: FotoOrdenDao,
) {

  fun buildWriteRequestIntentSender(photos: List<PhotoEntity>): IntentSender? {
    if (photos.isEmpty()) return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val uris = photos.map { Uri.parse(it.contentUri) }
    return MediaStore.createWriteRequest(context.contentResolver, uris).intentSender
  }

  fun buildTrashRequestIntentSender(photos: List<PhotoEntity>): IntentSender? {
    if (photos.isEmpty()) return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val uris = photos.map { Uri.parse(it.contentUri) }
    return MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender
  }

  suspend fun movePhotosPhysically(
    photos: List<PhotoEntity>,
    relativeSubfolder: String,
  ): PhysicalMoveResult = withContext(Dispatchers.IO) {
    val cleanSubfolder = sanitizeRelativeSubfolder(relativeSubfolder)
    val targetRelativePath = "Pictures/FotoOrden/$cleanSubfolder/"
    val targetBucket = cleanSubfolder.substringAfterLast('/')

    var moved = 0
    var alreadyThere = 0
    var failed = 0

    for (photo in photos) {
      val normalizedCurrent = photo.relativePath.trimEnd('/') + "/"
      if (normalizedCurrent.equals(targetRelativePath, ignoreCase = true)) {
        alreadyThere++
        continue
      }

      val uri = Uri.parse(photo.contentUri)
      val values = ContentValues().apply {
        put(MediaStore.Images.Media.RELATIVE_PATH, targetRelativePath)
      }

      val updatedRows = runCatching {
        context.contentResolver.update(uri, values, null, null)
      }.getOrElse { 0 }

      if (updatedRows > 0) {
        moved++
        dao.updatePhotoLocation(
          mediaStoreId = photo.mediaStoreId,
          relativePath = targetRelativePath,
          bucketName = targetBucket,
        )
      } else {
        failed++
      }
    }

    val fallback = moved == 0 && alreadyThere == 0 && failed > 0
    val message = when {
      fallback -> "Android no permitió mover físicamente estas fotos; se mantienen organizadas como álbum virtual en la app."
      failed > 0 -> "Movidas $moved fotos a $targetRelativePath ($failed quedaron en su carpeta original)."
      moved > 0 && alreadyThere > 0 -> "Movidas $moved fotos a $targetRelativePath ($alreadyThere ya estaban allí)."
      moved > 0 -> "Movidas $moved fotos a $targetRelativePath."
      else -> "Todas las fotos ya estaban en $targetRelativePath."
    }

    PhysicalMoveResult(
      targetFolder = targetRelativePath,
      movedCount = moved,
      alreadyInFolderCount = alreadyThere,
      failedCount = failed,
      fallbackToVirtualAlbum = fallback,
      message = message,
    )
  }

  /**
   * Fallback deletion on Android 10 (API 29) where createTrashRequest is unavailable.
   */
  suspend fun deleteLegacyApi29(photos: List<PhotoEntity>): Int = withContext(Dispatchers.IO) {
    var deleted = 0
    val deletedIds = ArrayList<Long>()
    for (photo in photos) {
      val rows = runCatching {
        context.contentResolver.delete(Uri.parse(photo.contentUri), null, null)
      }.getOrElse { 0 }
      if (rows > 0) {
        deleted++
        deletedIds.add(photo.mediaStoreId)
      }
    }
    if (deletedIds.isNotEmpty()) {
      dao.deletePhotosByIds(deletedIds)
      dao.deleteEmptyPersonClusters()
    }
    deleted
  }

  companion object {
    fun personSubfolder(displayName: String): String =
      "Personas/${sanitizeSegment(displayName)}"

    fun dateSubfolder(yearMonthKey: String): String =
      "Fechas/${sanitizeSegment(yearMonthKey)}"

    fun reviewSubfolder(): String = "Revisar_y_Borrar"

    fun sanitizeRelativeSubfolder(path: String): String {
      return path.split("/")
        .map { sanitizeSegment(it) }
        .filter { it.isNotBlank() }
        .joinToString("/")
        .ifBlank { "Otros" }
    }

    fun sanitizeSegment(raw: String): String {
      val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
      val withoutAccents = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
      val safe = withoutAccents
        .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
        .replace(Regex("\\s+"), "_")
        .replace(Regex("_+"), "_")
        .trim('_', '.')
      return safe.take(48).ifBlank { "Carpeta" }
    }
  }
}
