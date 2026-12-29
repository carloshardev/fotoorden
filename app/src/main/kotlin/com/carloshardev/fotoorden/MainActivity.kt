package com.carloshardev.fotoorden

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carloshardev.fotoorden.ui.FotoOrdenViewModel
import com.carloshardev.fotoorden.ui.MainTab
import com.carloshardev.fotoorden.ui.PendingSystemRequest
import com.carloshardev.fotoorden.ui.components.PermissionOnboardingScreen
import com.carloshardev.fotoorden.ui.components.ScanProgressBanner
import com.carloshardev.fotoorden.ui.screens.AnimalsDetailScreen
import com.carloshardev.fotoorden.ui.screens.DateDetailScreen
import com.carloshardev.fotoorden.ui.screens.DatesScreen
import com.carloshardev.fotoorden.ui.screens.PeopleScreen
import com.carloshardev.fotoorden.ui.screens.PersonDetailScreen
import com.carloshardev.fotoorden.ui.screens.ReviewScreen
import com.carloshardev.fotoorden.ui.screens.SettingsScreen
import com.carloshardev.fotoorden.ui.theme.FotoOrdenTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FotoOrdenTheme {
        FotoOrdenRoot()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FotoOrdenRoot(
  vm: FotoOrdenViewModel = viewModel(),
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  var hasGalleryPermission by remember {
    mutableStateOf(checkGalleryReadAccess(context))
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    val granted = checkGalleryReadAccess(context)
    hasGalleryPermission = granted
    if (granted) {
      vm.startGalleryScan()
    }
  }

  val systemIntentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    vm.onSystemRequestResult(result.resultCode == Activity.RESULT_OK)
  }

  val pendingSystemRequest by vm.pendingSystemRequest.collectAsStateWithLifecycle()
  LaunchedEffect(pendingSystemRequest) {
    val sender = when (val req = pendingSystemRequest) {
      is PendingSystemRequest.WriteAndMove -> req.intentSender
      is PendingSystemRequest.TrashPhotos -> req.intentSender
      null -> null
    }
    if (sender != null) {
      systemIntentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }
  }

  LaunchedEffect(Unit) {
    vm.snackbarMessages.collect { message ->
      snackbarHostState.showSnackbar(message)
    }
  }

  LaunchedEffect(hasGalleryPermission) {
    if (hasGalleryPermission) {
      vm.startGalleryScan()
    }
  }

  if (!hasGalleryPermission) {
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
      Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        PermissionOnboardingScreen(
          onGrantPermissions = {
            permissionLauncher.launch(requiredGalleryPermissions())
          },
        )
      }
    }
    return
  }

  val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
  val stats by vm.libraryStats.collectAsStateWithLifecycle()
  val scanProgress by vm.scanProgress.collectAsStateWithLifecycle()
  val persons by vm.persons.collectAsStateWithLifecycle()
  val mergeSuggestions by vm.mergeSuggestions.collectAsStateWithLifecycle()
  val dateGroups by vm.dateGroups.collectAsStateWithLifecycle()
  val animalPhotos by vm.animalPhotos.collectAsStateWithLifecycle()
  val reviewCategoryCounts by vm.reviewCategoryCounts.collectAsStateWithLifecycle()
  val reviewPendingPhotos by vm.reviewPendingPhotos.collectAsStateWithLifecycle()
  val trashQueuedPhotos by vm.trashQueuedPhotos.collectAsStateWithLifecycle()
  val selectedReviewCategory by vm.selectedReviewCategory.collectAsStateWithLifecycle()
  val selectedPersonId by vm.selectedPersonId.collectAsStateWithLifecycle()
  val selectedPersonPhotos by vm.selectedPersonPhotos.collectAsStateWithLifecycle()
  val selectedDateKey by vm.selectedDateKey.collectAsStateWithLifecycle()
  val selectedDatePhotos by vm.selectedDatePhotos.collectAsStateWithLifecycle()
  val showingAnimals by vm.showingAnimals.collectAsStateWithLifecycle()
  val similarityThreshold by vm.similarityThreshold.collectAsStateWithLifecycle()
  val isReclustering by vm.isReclustering.collectAsStateWithLifecycle()
  val lastReviewedPhotoId by vm.lastReviewedPhotoId.collectAsStateWithLifecycle()

  val activePerson = remember(persons, selectedPersonId) {
    persons.firstOrNull { it.id == selectedPersonId }
  }

  val isInDetailScreen = activePerson != null || selectedDateKey != null || showingAnimals

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      if (!isInDetailScreen) {
        TopAppBar(
          title = { Text(selectedTab.title) },
          actions = {
            IconButton(
              onClick = { vm.startGalleryScan() },
              enabled = !scanProgress.isRunning,
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Escanear galería",
              )
            }
          },
        )
      }
    },
    bottomBar = {
      if (!isInDetailScreen) {
        NavigationBar {
          MainTab.entries.forEach { tab ->
            val icon = when (tab) {
              MainTab.PEOPLE -> Icons.Rounded.Face
              MainTab.DATES -> Icons.Rounded.CalendarMonth
              MainTab.REVIEW -> Icons.Rounded.CleaningServices
              MainTab.SETTINGS -> Icons.Rounded.Tune
            }
            NavigationBarItem(
              selected = selectedTab == tab,
              onClick = { vm.selectTab(tab) },
              label = { Text(tab.title, maxLines = 1) },
              icon = {
                if (tab == MainTab.REVIEW && stats.reviewPendingCount > 0) {
                  BadgedBox(
                    badge = {
                      Badge {
                        val badgeLabel = if (stats.reviewPendingCount > 99) "99+" else "${stats.reviewPendingCount}"
                        Text(badgeLabel)
                      }
                    },
                  ) {
                    Icon(imageVector = icon, contentDescription = tab.title)
                  }
                } else {
                  Icon(imageVector = icon, contentDescription = tab.title)
                }
              },
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      ScanProgressBanner(
        progress = scanProgress,
        onCancel = { vm.cancelGalleryScan() },
      )

      when {
        activePerson != null -> {
          PersonDetailScreen(
            person = activePerson,
            allPersons = persons,
            photos = selectedPersonPhotos,
            onBack = { vm.closePersonDetail() },
            onRename = { id, name -> vm.renamePerson(id, name) },
            onMerge = { src, dst -> vm.mergePersons(src, dst) },
            onMoveToPhysicalFolder = { vm.requestMovePersonToPhysicalFolder(it) },
            onQueuePhotoForTrash = { vm.queuePhotoForTrash(it) },
          )
        }

        showingAnimals -> {
          AnimalsDetailScreen(
            photos = animalPhotos,
            onBack = { vm.closeAnimals() },
            onQueuePhotoForTrash = { vm.queuePhotoForTrash(it) },
          )
        }

        selectedDateKey != null -> {
          DateDetailScreen(
            yearMonthKey = selectedDateKey!!,
            photos = selectedDatePhotos,
            onBack = { vm.closeDateDetail() },
            onMoveToPhysicalFolder = { vm.requestMoveDateGroupToPhysicalFolder(it) },
            onQueuePhotoForTrash = { vm.queuePhotoForTrash(it) },
          )
        }

        else -> {
          when (selectedTab) {
            MainTab.PEOPLE -> PeopleScreen(
              persons = persons,
              mergeSuggestions = mergeSuggestions,
              stats = stats,
              isScanning = scanProgress.isRunning,
              onOpenPerson = { vm.openPerson(it) },
              onOpenAnimals = { vm.openAnimals() },
              onStartScan = { vm.startGalleryScan() },
              onAcceptMergeSuggestion = { vm.acceptMergeSuggestion(it) },
              onDismissMergeSuggestion = { vm.dismissMergeSuggestion(it) },
              onMergeMultiplePersons = { ids, name -> vm.mergeMultiplePersons(ids, name) },
            )

            MainTab.DATES -> DatesScreen(
              dateGroups = dateGroups,
              onOpenDateGroup = { vm.openDateGroup(it) },
            )

            MainTab.REVIEW -> ReviewScreen(
              pendingPhotos = reviewPendingPhotos,
              categoryCounts = reviewCategoryCounts,
              selectedCategory = selectedReviewCategory,
              trashQueuedPhotos = trashQueuedPhotos,
              canUndo = lastReviewedPhotoId != null,
              onSelectCategory = { vm.selectReviewCategory(it) },
              onKeepPhoto = { vm.keepReviewedPhoto(it) },
              onQueueForTrash = { vm.queuePhotoForTrash(it) },
              onQueueBatchForTrash = { vm.queuePhotosForTrash(it) },
              onUndoLast = { vm.undoLastReview() },
              onSendQueuedToSystemTrash = { vm.requestTrashQueuedPhotos() },
              onClearTrashQueue = { vm.clearTrashQueue() },
              onMovePendingToPhysicalFolder = { vm.requestMoveReviewPhotosToPhysicalFolder(it) },
            )

            MainTab.SETTINGS -> SettingsScreen(
              stats = stats,
              engineName = vm.engineName,
              similarityThreshold = similarityThreshold,
              isScanning = scanProgress.isRunning,
              isReclustering = isReclustering,
              onThresholdChange = { vm.updateSimilarityThreshold(it) },
              onReclusterNow = { vm.reclusterFacesNow() },
              onStartScan = { vm.startGalleryScan() },
              onResetAndRescan = { vm.resetAndRescanAll() },
            )
          }
        }
      }
    }
  }
}

private fun requiredGalleryPermissions(): Array<String> {
  return buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      add(Manifest.permission.READ_MEDIA_IMAGES)
    } else {
      add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      add(Manifest.permission.ACCESS_MEDIA_LOCATION)
    }
  }.toTypedArray()
}

private fun checkGalleryReadAccess(context: android.content.Context): Boolean {
  val fullAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
      PackageManager.PERMISSION_GRANTED
  } else {
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
      PackageManager.PERMISSION_GRANTED
  }
  if (fullAccess) return true

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    ) == PackageManager.PERMISSION_GRANTED
  }
  return false
}
