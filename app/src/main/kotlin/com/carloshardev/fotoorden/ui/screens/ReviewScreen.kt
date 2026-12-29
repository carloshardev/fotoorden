package com.carloshardev.fotoorden.ui.screens

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.carloshardev.fotoorden.data.db.ReviewCategory
import com.carloshardev.fotoorden.data.db.ReviewCategoryCount
import com.carloshardev.fotoorden.ui.components.PhotoGridTile
import com.carloshardev.fotoorden.ui.formatBytes
import com.carloshardev.fotoorden.ui.theme.CoralDanger
import com.carloshardev.fotoorden.ui.theme.SageKeep
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReviewScreen(
  pendingPhotos: List<PhotoEntity>,
  categoryCounts: List<ReviewCategoryCount>,
  selectedCategory: ReviewCategory?,
  trashQueuedPhotos: List<PhotoEntity>,
  canUndo: Boolean,
  onSelectCategory: (ReviewCategory?) -> Unit,
  onKeepPhoto: (Long) -> Unit,
  onQueueForTrash: (Long) -> Unit,
  onQueueBatchForTrash: (List<Long>) -> Unit,
  onUndoLast: () -> Unit,
  onSendQueuedToSystemTrash: () -> Unit,
  onClearTrashQueue: () -> Unit,
  onMovePendingToPhysicalFolder: (List<PhotoEntity>) -> Unit,
) {
  var isGridMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf(emptySet<Long>()) }

  val totalPendingCount = remember(categoryCounts) { categoryCounts.sumOf { it.count } }

  Column(modifier = Modifier.fillMaxSize()) {
    // Category filter chips + mode toggle
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 8.dp, top = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LazyRow(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 8.dp),
      ) {
        item {
          FilterChip(
            selected = selectedCategory == null,
            onClick = {
              selectedIds = emptySet()
              onSelectCategory(null)
            },
            label = { Text("Todas ($totalPendingCount)") },
          )
        }
        val categories = listOf(
          ReviewCategory.SCREENSHOT,
          ReviewCategory.DOCUMENT,
          ReviewCategory.BLURRY,
          ReviewCategory.OTHER_NON_LIVING,
        )
        items(categories) { cat ->
          val count = categoryCounts.firstOrNull { it.reviewCategory == cat.name }?.count ?: 0
          if (count > 0 || selectedCategory == cat) {
            FilterChip(
              selected = selectedCategory == cat,
              onClick = {
                selectedIds = emptySet()
                onSelectCategory(cat)
              },
              label = { Text("${cat.labelEs} ($count)") },
            )
          }
        }
      }

      FilledTonalIconButton(
        onClick = {
          isGridMode = !isGridMode
          selectedIds = emptySet()
        },
      ) {
        Icon(
          imageVector = if (isGridMode) Icons.Rounded.Style else Icons.Rounded.GridView,
          contentDescription = if (isGridMode) "Modo tarjetas" else "Modo cuadrícula",
        )
      }
    }

    // Main content
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (pendingPhotos.isEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = SageKeep,
            modifier = Modifier.size(60.dp),
          )
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "¡Todo revisado!",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "No quedan fotos sin personas ni animales pendientes en esta categoría.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          if (canUndo) {
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(onClick = onUndoLast) {
              Icon(imageVector = Icons.AutoMirrored.Rounded.Undo, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Deshacer último movimiento")
            }
          }
        }
      } else if (isGridMode) {
        Column(modifier = Modifier.fillMaxSize()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = if (selectedIds.isEmpty()) {
                "Toca fotos para seleccionar"
              } else {
                "${selectedIds.size} seleccionadas"
              },
              style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              TextButton(
                onClick = {
                  selectedIds = if (selectedIds.size == pendingPhotos.size) {
                    emptySet()
                  } else {
                    pendingPhotos.map { it.mediaStoreId }.toSet()
                  }
                },
              ) {
                Icon(
                  imageVector = Icons.Rounded.SelectAll,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (selectedIds.size == pendingPhotos.size) "Ninguna" else "Todas")
              }

              if (selectedIds.isNotEmpty()) {
                Button(
                  onClick = {
                    onQueueBatchForTrash(selectedIds.toList())
                    selectedIds = emptySet()
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = CoralDanger),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("A papelera")
                }
              }
            }
          }

          LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
          ) {
            items(pendingPhotos, key = { it.mediaStoreId }) { photo ->
              val isSelected = selectedIds.contains(photo.mediaStoreId)
              PhotoGridTile(
                photo = photo,
                selected = isSelected,
                badgeText = shortCategoryTag(photo.reviewCategory),
                onClick = {
                  selectedIds = if (isSelected) {
                    selectedIds - photo.mediaStoreId
                  } else {
                    selectedIds + photo.mediaStoreId
                  }
                },
              )
            }
          }
        }
      } else {
        // Fast Swipe Deck Mode
        val currentPhoto = pendingPhotos.first()
        SwipeReviewDeck(
          photo = currentPhoto,
          remainingCount = pendingPhotos.size,
          canUndo = canUndo,
          onKeep = { onKeepPhoto(currentPhoto.mediaStoreId) },
          onTrash = { onQueueForTrash(currentPhoto.mediaStoreId) },
          onUndo = onUndoLast,
          onMoveFolder = { onMovePendingToPhysicalFolder(pendingPhotos) },
        )
      }
    }

    // Sticky Trash Queue Action Bar
    if (trashQueuedPhotos.isNotEmpty()) {
      val queuedBytes = remember(trashQueuedPhotos) { trashQueuedPhotos.sumOf { it.sizeBytes } }
      Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${trashQueuedPhotos.size} en cola de papelera",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
              text = "Liberarás ${formatBytes(queuedBytes)} (recuperable 30 días)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
            )
          }
          TextButton(onClick = onClearTrashQueue) {
            Text("Vaciar", color = MaterialTheme.colorScheme.onErrorContainer)
          }
          Spacer(modifier = Modifier.width(4.dp))
          Button(
            onClick = onSendQueuedToSystemTrash,
            colors = ButtonDefaults.buttonColors(containerColor = CoralDanger),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Borrar")
          }
        }
      }
    }
  }
}

@Composable
private fun SwipeReviewDeck(
  photo: PhotoEntity,
  remainingCount: Int,
  canUndo: Boolean,
  onKeep: () -> Unit,
  onTrash: () -> Unit,
  onUndo: () -> Unit,
  onMoveFolder: () -> Unit,
) {
  var dragOffsetX by remember(photo.mediaStoreId) { mutableFloatStateOf(0f) }
  val animatedOffsetX by animateFloatAsState(targetValue = dragOffsetX, label = "swipeX")
  val rotation = (animatedOffsetX / 24f).coerceIn(-16f, 16f)
  val swipeThreshold = 220f

  val dateText = remember(photo.dateTakenMillis) {
    SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("es-ES")).format(Date(photo.dateTakenMillis))
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Desliza ← borrar  ·  conservar →",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      TextButton(
        onClick = onMoveFolder,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text("Apartar carpeta", style = MaterialTheme.typography.labelMedium)
      }
    }

    // Draggable photo card
    Card(
      shape = RoundedCornerShape(22.dp),
      elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
        .rotate(rotation)
        .pointerInput(photo.mediaStoreId) {
          detectDragGestures(
            onDragEnd = {
              when {
                dragOffsetX <= -swipeThreshold -> onTrash()
                dragOffsetX >= swipeThreshold -> onKeep()
                else -> dragOffsetX = 0f
              }
            },
            onDragCancel = { dragOffsetX = 0f },
            onDrag = { change, dragAmount ->
              change.consume()
              dragOffsetX += dragAmount.x
            },
          )
        },
    ) {
      Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
          model = Uri.parse(photo.contentUri),
          contentDescription = photo.displayName,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )

        // Swipe overlay stamp
        if (abs(animatedOffsetX) > 40f) {
          val isKeeping = animatedOffsetX > 0
          val stampColor = if (isKeeping) SageKeep else CoralDanger
          val stampText = if (isKeeping) "CONSERVAR" else "BORRAR"
          Surface(
            color = stampColor.copy(alpha = 0.88f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .align(if (isKeeping) Alignment.TopStart else Alignment.TopEnd)
              .padding(20.dp),
          ) {
            Text(
              text = stampText,
              color = Color.White,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }

        // Bottom info gradient
        Box(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
              ),
            )
            .padding(16.dp),
        ) {
          Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                color = Color.White.copy(alpha = 0.2f),
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = shortCategoryTag(photo.reviewCategory),
                  color = Color.White,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "$dateText · ${formatBytes(photo.sizeBytes)}",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium,
              )
              Spacer(modifier = Modifier.weight(1f))
              Text(
                text = "Quedan $remainingCount",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = photo.relativePath.ifBlank { photo.displayName },
              color = Color.White.copy(alpha = 0.78f),
              style = MaterialTheme.typography.bodySmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // Action buttons
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalIconButton(
        onClick = onTrash,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
          containerColor = CoralDanger.copy(alpha = 0.14f),
          contentColor = CoralDanger,
        ),
        modifier = Modifier.size(64.dp).clip(CircleShape),
      ) {
        Icon(
          imageVector = Icons.Rounded.Delete,
          contentDescription = "Enviar a papelera",
          modifier = Modifier.size(30.dp),
        )
      }

      FilledTonalIconButton(
        onClick = onUndo,
        enabled = canUndo,
        modifier = Modifier.size(48.dp).clip(CircleShape),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Undo,
          contentDescription = "Deshacer",
          modifier = Modifier.size(22.dp),
        )
      }

      FilledTonalIconButton(
        onClick = onKeep,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
          containerColor = SageKeep.copy(alpha = 0.14f),
          contentColor = SageKeep,
        ),
        modifier = Modifier.size(64.dp).clip(CircleShape),
      ) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = "Conservar",
          modifier = Modifier.size(30.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
  }
}

private fun shortCategoryTag(categoryName: String): String {
  return when (runCatching { ReviewCategory.valueOf(categoryName) }.getOrNull()) {
    ReviewCategory.SCREENSHOT -> "Captura"
    ReviewCategory.DOCUMENT -> "Documento"
    ReviewCategory.BLURRY -> "Borrosa"
    ReviewCategory.OTHER_NON_LIVING -> "Sin personas/animales"
    else -> "Revisar"
  }
}
