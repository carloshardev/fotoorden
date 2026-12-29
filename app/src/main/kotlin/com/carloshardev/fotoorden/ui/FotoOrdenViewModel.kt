package com.carloshardev.fotoorden.ui

import android.app.Application
import android.content.IntentSender
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.carloshardev.fotoorden.FotoOrdenApp
import com.carloshardev.fotoorden.data.ScanProgressState
import com.carloshardev.fotoorden.data.db.DateGroupSummary
import com.carloshardev.fotoorden.data.db.LibraryStats
import com.carloshardev.fotoorden.data.db.PersonSummary
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.carloshardev.fotoorden.data.db.ReviewCategory
import com.carloshardev.fotoorden.data.db.ReviewCategoryCount
import com.carloshardev.fotoorden.data.media.PhysicalFolderOrganizer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainTab(val title: String) {
  PEOPLE("Personas"),
  DATES("Fechas"),
  REVIEW("Revisa y borra"),
  SETTINGS("Ajustes"),
}

sealed interface PendingSystemRequest {
  data class WriteAndMove(
    val intentSender: IntentSender,
    val photos: List<PhotoEntity>,
    val relativeSubfolder: String,
    val personIdToRecord: Long? = null,
  ) : PendingSystemRequest

  data class TrashPhotos(
    val intentSender: IntentSender,
    val photos: List<PhotoEntity>,
  ) : PendingSystemRequest
}

@OptIn(ExperimentalCoroutinesApi::class)
class FotoOrdenViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = (application as FotoOrdenApp).repository

  val engineName: String = repository.engineInfo.first
  val defaultThreshold: Float = repository.engineInfo.second

  private val _selectedTab = MutableStateFlow(MainTab.PEOPLE)
  val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

  private val _selectedPersonId = MutableStateFlow<Long?>(null)
  val selectedPersonId: StateFlow<Long?> = _selectedPersonId.asStateFlow()

  private val _selectedDateKey = MutableStateFlow<String?>(null)
  val selectedDateKey: StateFlow<String?> = _selectedDateKey.asStateFlow()

  private val _showingAnimals = MutableStateFlow(false)
  val showingAnimals: StateFlow<Boolean> = _showingAnimals.asStateFlow()

  private val _selectedReviewCategory = MutableStateFlow<ReviewCategory?>(null)
  val selectedReviewCategory: StateFlow<ReviewCategory?> = _selectedReviewCategory.asStateFlow()

  private val _similarityThreshold = MutableStateFlow(defaultThreshold)
  val similarityThreshold: StateFlow<Float> = _similarityThreshold.asStateFlow()

  private val _isReclustering = MutableStateFlow(false)
  val isReclustering: StateFlow<Boolean> = _isReclustering.asStateFlow()

  private val _lastReviewedPhotoId = MutableStateFlow<Long?>(null)
  val lastReviewedPhotoId: StateFlow<Long?> = _lastReviewedPhotoId.asStateFlow()

  private val _pendingSystemRequest = MutableStateFlow<PendingSystemRequest?>(null)
  val pendingSystemRequest: StateFlow<PendingSystemRequest?> = _pendingSystemRequest.asStateFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

  val libraryStats: StateFlow<LibraryStats> = repository.libraryStats
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryStats())

  val scanProgress: StateFlow<ScanProgressState> = repository.scanProgress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScanProgressState())

  val persons: StateFlow<List<PersonSummary>> = repository.personSummaries
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val mergeSuggestions: StateFlow<List<com.carloshardev.fotoorden.data.PersonMergeSuggestion>> =
    repository.mergeSuggestions
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val dateGroups: StateFlow<List<DateGroupSummary>> = repository.dateGroups
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val animalPhotos: StateFlow<List<PhotoEntity>> = repository.animalPhotos
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val reviewCategoryCounts: StateFlow<List<ReviewCategoryCount>> = repository.reviewCategoryCounts
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val reviewPendingPhotos: StateFlow<List<PhotoEntity>> = _selectedReviewCategory
    .flatMapLatest { category -> repository.observeReviewPendingPhotos(category) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val trashQueuedPhotos: StateFlow<List<PhotoEntity>> = repository.trashQueuedPhotos
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val selectedPersonPhotos: StateFlow<List<PhotoEntity>> = _selectedPersonId
    .flatMapLatest { id ->
      if (id == null) flowOf(emptyList()) else repository.observePhotosByPerson(id)
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val selectedDatePhotos: StateFlow<List<PhotoEntity>> = _selectedDateKey
    .flatMapLatest { key ->
      if (key == null) flowOf(emptyList()) else repository.observePhotosByDateGroup(key)
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  fun selectTab(tab: MainTab) {
    _selectedTab.value = tab
    _selectedPersonId.value = null
    _selectedDateKey.value = null
    _showingAnimals.value = false
  }

  fun openPerson(personId: Long) {
    _selectedPersonId.value = personId
  }

  fun closePersonDetail() {
    _selectedPersonId.value = null
  }

  fun openAnimals() {
    _showingAnimals.value = true
  }

  fun closeAnimals() {
    _showingAnimals.value = false
  }

  fun openDateGroup(yearMonthKey: String) {
    _selectedDateKey.value = yearMonthKey
  }

  fun closeDateDetail() {
    _selectedDateKey.value = null
  }

  fun selectReviewCategory(category: ReviewCategory?) {
    _selectedReviewCategory.value = category
  }

  fun updateSimilarityThreshold(value: Float) {
    _similarityThreshold.value = value.coerceIn(0.45f, 0.95f)
  }

  fun startGalleryScan() {
    repository.startGalleryScan(_similarityThreshold.value)
  }

  fun cancelGalleryScan() {
    repository.cancelGalleryScan()
    _snackbarMessages.tryEmit("Escaneo pausado. El progreso analizado se conserva.")
  }

  fun renamePerson(personId: Long, newName: String) {
    viewModelScope.launch {
      repository.renamePerson(personId, newName)
      _snackbarMessages.tryEmit("Persona renombrada a \"${newName.trim()}\"")
    }
  }

  fun mergePersons(sourcePersonId: Long, targetPersonId: Long) {
    viewModelScope.launch {
      repository.mergePersons(sourcePersonId, targetPersonId)
      if (_selectedPersonId.value == sourcePersonId) {
        _selectedPersonId.value = targetPersonId
      }
      _snackbarMessages.tryEmit("Personas fusionadas correctamente.")
    }
  }

  fun acceptMergeSuggestion(suggestion: com.carloshardev.fotoorden.data.PersonMergeSuggestion) {
    viewModelScope.launch {
      val (target, source) = when {
        !suggestion.personA.name.isNullOrBlank() -> suggestion.personA to suggestion.personB
        !suggestion.personB.name.isNullOrBlank() -> suggestion.personB to suggestion.personA
        suggestion.personA.photoCount >= suggestion.personB.photoCount -> suggestion.personA to suggestion.personB
        else -> suggestion.personB to suggestion.personA
      }
      repository.mergePersons(sourcePersonId = source.id, targetPersonId = target.id)
      _snackbarMessages.tryEmit("¡Unidas en \"${target.displayName}\"!")
    }
  }

  fun dismissMergeSuggestion(suggestion: com.carloshardev.fotoorden.data.PersonMergeSuggestion) {
    viewModelScope.launch {
      repository.dismissMergeSuggestion(suggestion.personA.id, suggestion.personB.id)
    }
  }

  fun mergeMultiplePersons(personIds: List<Long>, customName: String?) {
    if (personIds.size < 2) return
    viewModelScope.launch {
      repository.mergeMultiplePersons(personIds = personIds, customName = customName)
      val label = customName?.trim()?.takeIf { it.isNotEmpty() }
      _snackbarMessages.tryEmit(
        if (label != null) {
          "${personIds.size} grupos unidos en \"$label\"."
        } else {
          "${personIds.size} grupos unidos en una sola persona."
        },
      )
    }
  }

  fun reclusterFacesNow() {
    viewModelScope.launch {
      _isReclustering.value = true
      try {
        val count = repository.reclusterAllFaces(_similarityThreshold.value)
        _snackbarMessages.tryEmit("Reagrupación lista: $count personas detectadas.")
      } finally {
        _isReclustering.value = false
      }
    }
  }

  fun resetAndRescanAll() {
    viewModelScope.launch {
      repository.resetAndRescan(_similarityThreshold.value)
      _snackbarMessages.tryEmit("Reanalizando toda la galería desde cero...")
    }
  }

  fun keepReviewedPhoto(photoId: Long) {
    viewModelScope.launch {
      repository.markPhotoKeep(photoId)
      _lastReviewedPhotoId.value = photoId
    }
  }

  fun queuePhotoForTrash(photoId: Long) {
    viewModelScope.launch {
      repository.queuePhotoForTrash(photoId)
      _lastReviewedPhotoId.value = photoId
    }
  }

  fun queuePhotosForTrash(photoIds: List<Long>) {
    viewModelScope.launch {
      repository.queuePhotosForTrash(photoIds)
      _snackbarMessages.tryEmit("${photoIds.size} fotos añadidas a la cola de papelera.")
    }
  }

  fun undoLastReview() {
    val lastId = _lastReviewedPhotoId.value ?: return
    viewModelScope.launch {
      repository.restoreToPendingReview(lastId)
      _lastReviewedPhotoId.value = null
    }
  }

  fun clearTrashQueue() {
    viewModelScope.launch {
      repository.clearTrashQueue()
      _snackbarMessages.tryEmit("Cola de papelera vaciada; las fotos volvieron a pendientes.")
    }
  }

  fun requestMovePersonToPhysicalFolder(person: PersonSummary) {
    viewModelScope.launch {
      val photos = repository.getPhotosForPerson(person.id)
      val subfolder = PhysicalFolderOrganizer.personSubfolder(person.displayName)
      requestPhysicalMove(photos = photos, relativeSubfolder = subfolder, personId = person.id)
    }
  }

  fun requestMoveDateGroupToPhysicalFolder(yearMonthKey: String) {
    viewModelScope.launch {
      val photos = repository.getPhotosForDateGroup(yearMonthKey)
      val subfolder = PhysicalFolderOrganizer.dateSubfolder(yearMonthKey)
      requestPhysicalMove(photos = photos, relativeSubfolder = subfolder, personId = null)
    }
  }

  fun requestMoveReviewPhotosToPhysicalFolder(photos: List<PhotoEntity>) {
    viewModelScope.launch {
      requestPhysicalMove(
        photos = photos,
        relativeSubfolder = PhysicalFolderOrganizer.reviewSubfolder(),
        personId = null,
      )
    }
  }

  private suspend fun requestPhysicalMove(
    photos: List<PhotoEntity>,
    relativeSubfolder: String,
    personId: Long?,
  ) {
    if (photos.isEmpty()) {
      _snackbarMessages.tryEmit("No hay fotos para mover.")
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val sender = repository.buildWriteRequestIntentSender(photos)
      if (sender != null) {
        _pendingSystemRequest.value = PendingSystemRequest.WriteAndMove(
          intentSender = sender,
          photos = photos,
          relativeSubfolder = relativeSubfolder,
          personIdToRecord = personId,
        )
        return
      }
    }
    // Android 10 fallback: try direct update or fall back to virtual album
    val result = repository.movePhotosPhysically(photos, relativeSubfolder, personId)
    _snackbarMessages.tryEmit(result.message)
  }

  fun requestTrashQueuedPhotos() {
    viewModelScope.launch {
      val queued = repository.getTrashQueuedPhotos()
      if (queued.isEmpty()) {
        _snackbarMessages.tryEmit("No hay fotos en la cola de papelera.")
        return@launch
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val sender = repository.buildTrashRequestIntentSender(queued)
        if (sender != null) {
          _pendingSystemRequest.value = PendingSystemRequest.TrashPhotos(
            intentSender = sender,
            photos = queued,
          )
          return@launch
        }
      }
      val deleted = repository.deleteLegacyApi29(queued)
      _snackbarMessages.tryEmit("Eliminadas $deleted fotos.")
    }
  }

  fun onSystemRequestResult(granted: Boolean) {
    val req = _pendingSystemRequest.value ?: return
    _pendingSystemRequest.value = null

    viewModelScope.launch {
      when (req) {
        is PendingSystemRequest.WriteAndMove -> {
          if (granted) {
            val result = repository.movePhotosPhysically(
              photos = req.photos,
              relativeSubfolder = req.relativeSubfolder,
              personIdToRecord = req.personIdToRecord,
            )
            _snackbarMessages.tryEmit(result.message)
          } else {
            _snackbarMessages.tryEmit(
              "Permiso no concedido. Tus fotos siguen organizadas en álbum virtual dentro de la app.",
            )
          }
        }
        is PendingSystemRequest.TrashPhotos -> {
          if (granted) {
            val totalBytes = req.photos.sumOf { it.sizeBytes }
            repository.onSystemTrashConfirmed(req.photos.map { it.mediaStoreId })
            _snackbarMessages.tryEmit(
              "${req.photos.size} fotos enviadas a la papelera de Android (${formatBytes(totalBytes)} liberados).",
            )
          } else {
            _snackbarMessages.tryEmit("Borrado cancelado. Ninguna foto fue eliminada.")
          }
        }
      }
    }
  }
}

fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 MB"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format("%.2f GB", gb)
    mb >= 1.0 -> String.format("%.1f MB", mb)
    else -> String.format("%.0f KB", kb)
  }
}

fun spanishMonthName(month: Int): String = when (month) {
  1 -> "Enero"
  2 -> "Febrero"
  3 -> "Marzo"
  4 -> "Abril"
  5 -> "Mayo"
  6 -> "Junio"
  7 -> "Julio"
  8 -> "Agosto"
  9 -> "Septiembre"
  10 -> "Octubre"
  11 -> "Noviembre"
  12 -> "Diciembre"
  else -> "Mes $month"
}
