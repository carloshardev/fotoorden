package com.carloshardev.fotoorden.ui.screens

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.carloshardev.fotoorden.data.PersonMergeSuggestion
import com.carloshardev.fotoorden.data.db.LibraryStats
import com.carloshardev.fotoorden.data.db.PersonSummary
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.carloshardev.fotoorden.ui.components.PhotoGridTile
import com.carloshardev.fotoorden.ui.components.PhotoInspectorDialog
import java.io.File
import kotlin.math.roundToInt

@Composable
fun PeopleScreen(
  persons: List<PersonSummary>,
  mergeSuggestions: List<PersonMergeSuggestion>,
  stats: LibraryStats,
  isScanning: Boolean,
  onOpenPerson: (Long) -> Unit,
  onOpenAnimals: () -> Unit,
  onStartScan: () -> Unit,
  onAcceptMergeSuggestion: (PersonMergeSuggestion) -> Unit,
  onDismissMergeSuggestion: (PersonMergeSuggestion) -> Unit,
  onMergeMultiplePersons: (List<Long>, String?) -> Unit,
) {
  var isMultiMergeMode by remember { mutableStateOf(false) }
  var selectedPersonIds by remember { mutableStateOf(emptySet<Long>()) }
  var showConfirmMultiMergeDialog by remember { mutableStateOf(false) }

  if (persons.isEmpty() && stats.photosWithAnimals == 0) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(32.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Rounded.Face,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(56.dp),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = if (isScanning) "Buscando caras en tu galería..." else "Aún no hay personas agrupadas",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Escanea tu galería para agrupar automáticamente las fotos de cada persona por su cara.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (!isScanning) {
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onStartScan, shape = RoundedCornerShape(12.dp)) {
          Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Analizar galería ahora")
        }
      }
    }
    return
  }

  Column(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 112.dp),
      contentPadding = PaddingValues(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) {
      // Action header: multi-select merge toggle
      if (persons.size >= 2) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = if (isMultiMergeMode) {
                "Toca las caras que sean la misma persona"
              } else {
                "${persons.size} grupos detectados"
              },
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            if (isMultiMergeMode) {
              TextButton(
                onClick = {
                  isMultiMergeMode = false
                  selectedPersonIds = emptySet()
                },
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cancelar")
              }
            } else {
              FilledTonalButton(
                onClick = {
                  isMultiMergeMode = true
                  selectedPersonIds = emptySet()
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.GroupAdd,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Unir personas")
              }
            }
          }
        }
      }

      // Smart automatic suggestion card: "¿Son la misma persona?"
      if (!isMultiMergeMode && mergeSuggestions.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          MergeSuggestionCard(
            suggestion = mergeSuggestions.first(),
            totalSuggestions = mergeSuggestions.size,
            onAccept = { onAcceptMergeSuggestion(mergeSuggestions.first()) },
            onDismiss = { onDismissMergeSuggestion(mergeSuggestions.first()) },
          )
        }
      }

      // Animals shortcut card
      if (!isMultiMergeMode && stats.photosWithAnimals > 0) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          Card(
            onClick = onOpenAnimals,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Pets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                  )
                }
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Mascotas y animales",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text = "${stats.photosWithAnimals} fotos protegidas fuera de \"Revisa y borra\"",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
              }
            }
          }
        }
      }

      items(persons, key = { it.id }) { person ->
        val isSelected = selectedPersonIds.contains(person.id)
        PersonAvatarCard(
          person = person,
          isSelectionMode = isMultiMergeMode,
          isSelected = isSelected,
          onClick = {
            if (isMultiMergeMode) {
              selectedPersonIds = if (isSelected) {
                selectedPersonIds - person.id
              } else {
                selectedPersonIds + person.id
              }
            } else {
              onOpenPerson(person.id)
            }
          },
          onLongClick = {
            if (!isMultiMergeMode && persons.size >= 2) {
              isMultiMergeMode = true
              selectedPersonIds = setOf(person.id)
            }
          },
        )
      }
    }

    // Sticky bottom merge action bar when selecting multiple people
    if (isMultiMergeMode) {
      Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = when (selectedPersonIds.size) {
                0 -> "Selecciona al menos 2 grupos"
                1 -> "1 seleccionado · elige otro más"
                else -> "${selectedPersonIds.size} grupos seleccionados"
              },
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = "Se juntarán todas sus fotos en una sola persona",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
          }
          Button(
            onClick = { showConfirmMultiMergeDialog = true },
            enabled = selectedPersonIds.size >= 2,
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.MergeType,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Unir (${selectedPersonIds.size})")
          }
        }
      }
    }
  }

  if (showConfirmMultiMergeDialog) {
    val selectedList = remember(persons, selectedPersonIds) {
      persons.filter { selectedPersonIds.contains(it.id) }
    }
    val suggestedName = remember(selectedList) {
      selectedList.firstOrNull { !it.name.isNullOrBlank() }?.name.orEmpty()
    }
    var finalName by remember(showConfirmMultiMergeDialog, suggestedName) {
      mutableStateOf(suggestedName)
    }
    val totalPhotos = remember(selectedList) { selectedList.sumOf { it.photoCount } }

    AlertDialog(
      onDismissRequest = { showConfirmMultiMergeDialog = false },
      title = { Text("Unir ${selectedList.size} grupos en 1 persona") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Se unirán ~$totalPhotos fotos en un mismo grupo y el motor facial aprenderá mejor a reconocer a esta persona.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = finalName,
            onValueChange = { finalName = it },
            label = { Text("Nombre de la persona (opcional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onMergeMultiplePersons(selectedPersonIds.toList(), finalName.takeIf { it.isNotBlank() })
            showConfirmMultiMergeDialog = false
            isMultiMergeMode = false
            selectedPersonIds = emptySet()
          },
        ) {
          Text("Unir ahora")
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmMultiMergeDialog = false }) {
          Text("Cancelar")
        }
      },
    )
  }
}

@Composable
private fun MergeSuggestionCard(
  suggestion: PersonMergeSuggestion,
  totalSuggestions: Int,
  onAccept: () -> Unit,
  onDismiss: () -> Unit,
) {
  val pct = (suggestion.similarity * 100f).roundToInt().coerceIn(1, 99)

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    ),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "¿Son la misma persona?",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        ) {
          Text(
            text = "$pct% parecido · 1/$totalSuggestions",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SuggestionFaceMini(person = suggestion.personA, modifier = Modifier.weight(1f))
        Icon(
          imageVector = Icons.Rounded.CompareArrows,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 8.dp).size(26.dp),
        )
        SuggestionFaceMini(person = suggestion.personB, modifier = Modifier.weight(1f))
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("No son")
        }
        Button(
          onClick = onAccept,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Sí, unir")
        }
      }
    }
  }
}

@Composable
private fun SuggestionFaceMini(
  person: PersonSummary,
  modifier: Modifier = Modifier,
) {
  val model: Any? = remember(person.coverFacePath, person.coverPhotoUri) {
    person.coverFacePath?.let { File(it) }?.takeIf { it.exists() }
      ?: person.coverPhotoUri?.let { Uri.parse(it) }
  }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    AsyncImage(
      model = model,
      contentDescription = person.displayName,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .size(68.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceVariant),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = person.displayName,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
    Text(
      text = "${person.photoCount} fotos",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonAvatarCard(
  person: PersonSummary,
  isSelectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  val imageModel: Any? = remember(person.coverFacePath, person.coverPhotoUri) {
    val cropFile = person.coverFacePath?.let { File(it) }
    when {
      cropFile != null && cropFile.exists() -> cropFile
      person.coverPhotoUri != null -> Uri.parse(person.coverPhotoUri)
      else -> null
    }
  }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .clip(RoundedCornerShape(16.dp))
      .combinedClickable(onClick = onClick, onLongClick = onLongClick)
      .padding(6.dp),
  ) {
    Box(contentAlignment = Alignment.BottomEnd) {
      AsyncImage(
        model = imageModel,
        contentDescription = person.displayName,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(92.dp)
          .clip(CircleShape)
          .then(
            if (isSelected) {
              Modifier.border(3.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
            } else {
              Modifier
            },
          )
          .background(MaterialTheme.colorScheme.surfaceVariant),
      )

      if (isSelectionMode) {
        Surface(
          shape = CircleShape,
          color = if (isSelected) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
          },
          modifier = Modifier
            .size(28.dp)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Seleccionada",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      } else {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primary,
        ) {
          Text(
            text = "${person.photoCount}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = person.displayName,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
    if (!person.physicalFolderName.isNullOrBlank()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.Folder,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(12.dp),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
          text = "Carpeta",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
  person: PersonSummary,
  allPersons: List<PersonSummary>,
  photos: List<PhotoEntity>,
  onBack: () -> Unit,
  onRename: (Long, String) -> Unit,
  onMerge: (sourceId: Long, targetId: Long) -> Unit,
  onMoveToPhysicalFolder: (PersonSummary) -> Unit,
  onQueuePhotoForTrash: (Long) -> Unit,
) {
  var showRenameDialog by remember { mutableStateOf(false) }
  var showMergeDialog by remember { mutableStateOf(false) }
  var inspectedPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

  Column(modifier = Modifier.fillMaxSize()) {
    TopAppBar(
      title = {
        Column {
          Text(
            text = person.displayName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${photos.size} fotos",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      navigationIcon = {
        IconButton(onClick = onBack) {
          Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
        }
      },
      actions = {
        IconButton(onClick = { showRenameDialog = true }) {
          Icon(imageVector = Icons.Rounded.Edit, contentDescription = "Renombrar")
        }
        if (allPersons.size > 1) {
          IconButton(onClick = { showMergeDialog = true }) {
            Icon(imageVector = Icons.AutoMirrored.Rounded.MergeType, contentDescription = "Fusionar persona")
          }
        }
      },
    )

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
        onClick = { onMoveToPhysicalFolder(person) },
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(imageVector = Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Mover a carpeta física",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = { showRenameDialog = true },
        shape = RoundedCornerShape(12.dp),
      ) {
        Text("Nombre")
      }
    }

    if (!person.physicalFolderName.isNullOrBlank()) {
      Text(
        text = "Carpeta física: ${person.physicalFolderName}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
      )
    }

    LazyVerticalGrid(
      columns = GridCells.Fixed(3),
      contentPadding = PaddingValues(12.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      items(photos, key = { it.mediaStoreId }) { photo ->
        PhotoGridTile(
          photo = photo,
          onClick = { inspectedPhoto = photo },
          badgeText = if (photo.faceCount > 1) "${photo.faceCount} pers." else null,
        )
      }
    }
  }

  if (showRenameDialog) {
    var nameInput by remember(person.id) { mutableStateOf(person.name.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text("Nombrar persona") },
      text = {
        OutlinedTextField(
          value = nameInput,
          onValueChange = { nameInput = it },
          label = { Text("Nombre (ej. Mamá, Carlos)") },
          singleLine = true,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (nameInput.isNotBlank()) {
              onRename(person.id, nameInput)
            }
            showRenameDialog = false
          },
        ) {
          Text("Guardar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) {
          Text("Cancelar")
        }
      },
    )
  }

  if (showMergeDialog) {
    val others = allPersons.filter { it.id != person.id }
    AlertDialog(
      onDismissRequest = { showMergeDialog = false },
      title = { Text("Fusionar con otra persona") },
      text = {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.height(280.dp),
        ) {
          items(others, key = { it.id }) { target ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onMerge(person.id, target.id)
                  showMergeDialog = false
                }
                .padding(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val model: Any? = target.coverFacePath?.let { File(it) }?.takeIf { it.exists() }
                ?: target.coverPhotoUri?.let { Uri.parse(it) }
              AsyncImage(
                model = model,
                contentDescription = target.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text(text = target.displayName, style = MaterialTheme.typography.bodyLarge)
                Text(
                  text = "${target.photoCount} fotos",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showMergeDialog = false }) {
          Text("Cancelar")
        }
      },
    )
  }

  inspectedPhoto?.let { photo ->
    PhotoInspectorDialog(
      photo = photo,
      onDismiss = { inspectedPhoto = null },
      onQueueForTrash = onQueuePhotoForTrash,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimalsDetailScreen(
  photos: List<PhotoEntity>,
  onBack: () -> Unit,
  onQueuePhotoForTrash: (Long) -> Unit,
) {
  var inspectedPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

  Column(modifier = Modifier.fillMaxSize()) {
    TopAppBar(
      title = {
        Column {
          Text("Mascotas y animales")
          Text(
            text = "${photos.size} fotos",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      navigationIcon = {
        IconButton(onClick = onBack) {
          Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
        }
      },
    )

    LazyVerticalGrid(
      columns = GridCells.Fixed(3),
      contentPadding = PaddingValues(12.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      items(photos, key = { it.mediaStoreId }) { photo ->
        PhotoGridTile(
          photo = photo,
          onClick = { inspectedPhoto = photo },
          badgeText = photo.animalLabels.substringBefore(",").takeIf { it.isNotBlank() },
        )
      }
    }
  }

  inspectedPhoto?.let { photo ->
    PhotoInspectorDialog(
      photo = photo,
      onDismiss = { inspectedPhoto = null },
      onQueueForTrash = onQueuePhotoForTrash,
    )
  }
}
