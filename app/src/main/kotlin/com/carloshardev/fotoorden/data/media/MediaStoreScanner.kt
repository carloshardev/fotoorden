package com.carloshardev.fotoorden.data.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.carloshardev.fotoorden.data.db.FotoOrdenDao
import com.carloshardev.fotoorden.data.db.PhotoEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class GallerySyncResult(
  val totalFound: Int,
  val newlyAdded: Int,
  val removedMissing: Int,
)

class MediaStoreScanner(
  private val context: Context,
  private val dao: FotoOrdenDao,
) {
  suspend fun syncGallery(): GallerySyncResult = withContext(Dispatchers.IO) {
    val existingIds = dao.getAllPhotoIds().toHashSet()
    val foundIds = HashSet<Long>()
    val newBatch = ArrayList<PhotoEntity>(200)
    var newlyAdded = 0

    val projection = arrayOf(
      MediaStore.Images.Media._ID,
      MediaStore.Images.Media.DISPLAY_NAME,
      MediaStore.Images.Media.RELATIVE_PATH,
      MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
      MediaStore.Images.Media.DATE_TAKEN,
      MediaStore.Images.Media.DATE_ADDED,
      MediaStore.Images.Media.DATE_MODIFIED,
      MediaStore.Images.Media.SIZE,
      MediaStore.Images.Media.WIDTH,
      MediaStore.Images.Media.HEIGHT,
    )

    val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
      MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }

    val calendar = Calendar.getInstance()

    context.contentResolver.query(
      collection,
      projection,
      null,
      null,
      sortOrder,
    )?.use { cursor ->
      val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
      val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
      val relPathCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
      val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
      val dateTakenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
      val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
      val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
      val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
      val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
      val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

      while (cursor.moveToNext()) {
        val id = cursor.getLong(idCol)
        foundIds.add(id)

        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
        val displayName = cursor.getString(nameCol) ?: "foto_$id.jpg"
        val relativePath = cursor.getString(relPathCol) ?: ""
        val bucketName = cursor.getString(bucketCol) ?: ""
        val sizeBytes = cursor.getLong(sizeCol)
        val width = cursor.getInt(widthCol)
        val height = cursor.getInt(heightCol)
        val dateModifiedSec = cursor.getLong(dateModCol)
        val dateAddedSec = cursor.getLong(dateAddedCol)
        val rawDateTaken = cursor.getLong(dateTakenCol)

        val effectiveDateMillis = resolveTimestampMillis(
          uri = uri,
          rawDateTaken = rawDateTaken,
          dateModifiedSec = dateModifiedSec,
          dateAddedSec = dateAddedSec,
          shouldReadExif = !existingIds.contains(id) && rawDateTaken <= 0L,
        )

        calendar.timeInMillis = effectiveDateMillis
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val yearMonthKey = String.format(Locale.US, "%04d-%02d", year, month)

        val isScreenshot = isLikelyScreenshot(
          displayName = displayName,
          relativePath = relativePath,
          bucketName = bucketName,
        )

        if (existingIds.contains(id)) {
          dao.updatePhotoMetadata(
            mediaStoreId = id,
            contentUri = uri.toString(),
            displayName = displayName,
            relativePath = relativePath,
            bucketName = bucketName,
            dateTakenMillis = effectiveDateMillis,
            year = year,
            month = month,
            yearMonthKey = yearMonthKey,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            dateModifiedSeconds = dateModifiedSec,
          )
        } else {
          newlyAdded++
          newBatch.add(
            PhotoEntity(
              mediaStoreId = id,
              contentUri = uri.toString(),
              displayName = displayName,
              relativePath = relativePath,
              bucketName = bucketName,
              dateTakenMillis = effectiveDateMillis,
              year = year,
              month = month,
              yearMonthKey = yearMonthKey,
              sizeBytes = sizeBytes,
              width = width,
              height = height,
              dateModifiedSeconds = dateModifiedSec,
              isScreenshot = isScreenshot,
            ),
          )
          if (newBatch.size >= 200) {
            dao.insertPhotosIgnore(newBatch.toList())
            newBatch.clear()
          }
        }
      }
    }

    if (newBatch.isNotEmpty()) {
      dao.insertPhotosIgnore(newBatch)
    }

    val missingIds = existingIds.filterNot { foundIds.contains(it) }
    if (missingIds.isNotEmpty()) {
      missingIds.chunked(500).forEach { chunk ->
        dao.deletePhotosByIds(chunk)
      }
      dao.deleteEmptyPersonClusters()
    }

    GallerySyncResult(
      totalFound = foundIds.size,
      newlyAdded = newlyAdded,
      removedMissing = missingIds.size,
    )
  }

  private fun resolveTimestampMillis(
    uri: Uri,
    rawDateTaken: Long,
    dateModifiedSec: Long,
    dateAddedSec: Long,
    shouldReadExif: Boolean,
  ): Long {
    if (rawDateTaken > 0L) return rawDateTaken
    if (shouldReadExif) {
      readExifDateMillis(uri)?.let { return it }
    }
    if (dateModifiedSec > 0L) return dateModifiedSec * 1000L
    if (dateAddedSec > 0L) return dateAddedSec * 1000L
    return System.currentTimeMillis()
  }

  private fun readExifDateMillis(uri: Uri): Long? {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val exif = ExifInterface(stream)
        val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
          ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
          ?: return null
        val parser = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        parser.parse(raw)?.time
      }
    }.getOrNull()
  }

  companion object {
    fun isLikelyScreenshot(
      displayName: String,
      relativePath: String,
      bucketName: String,
    ): Boolean {
      val combined = "$displayName $relativePath $bucketName".lowercase(Locale.ROOT)
      return combined.contains("screenshot") ||
        combined.contains("captura") ||
        combined.contains("screen_") ||
        combined.contains("screencap")
    }
  }
}
