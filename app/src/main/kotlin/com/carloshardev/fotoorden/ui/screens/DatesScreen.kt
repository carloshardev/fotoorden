package com.carloshardev.fotoorden.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.carloshardev.fotoorden.data.db.DateGroupSummary
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.carloshardev.fotoorden.ui.components.PhotoGridTile
import com.carloshardev.fotoorden.ui.components.PhotoInspectorDialog
import com.carloshardev.fotoorden.ui.formatBytes
import com.carloshardev.fotoorden.ui.spanishMonthName

@Composable
fun DatesScreen(
  dateGroups: List<DateGroupSummary>,
  onOpenDateGroup: (String) -> Unit,
) {
  if (dateGroups.isEmpty()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(32.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Rounded.CalendarMonth,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(56.dp),
      )
      Spacer(modifier = Modifier.height(14.dp))
      Text(
        text = "No se encontraron fotos todavía",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Pulsa el botón de escanear para organizar tus fotos por año y mes.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    return
  }

  val groupedByYear = remember(dateGroups) {
    dateGroups.groupBy { it.year }.toSortedMap(compareByDescending { it })
  }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    groupedByYear.forEach { (year, months) ->
      item(key = "year_$year") {
        val totalInYear = months.sumOf { it.photoCount }
        Text(
          text = "$year  ·  $totalInYear fotos",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
      }

      items(months, key = { it.yearMonthKey }) { group ->
        Card(
          onClick = { onOpenDateGroup(group.yearMonthKey) },
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AsyncImage(
              model = Uri.parse(group.coverUri),
              contentDescription = group.yearMonthKey,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${spanishMonthName(group.month)} ${group.year}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = "${group.photoCount} fotos · ${formatBytes(group.totalBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.Rounded.ChevronRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDetailScreen(
  yearMonthKey: String,
  photos: List<PhotoEntity>,
  onBack: () -> Unit,
  onMoveToPhysicalFolder: (String) -> Unit,
  onQueuePhotoForTrash: (Long) -> Unit,
) {
  var inspectedPhoto by remember { mutableStateOf<PhotoEntity?>(null) }

  val titleLabel = remember(yearMonthKey) {
    val parts = yearMonthKey.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull()
    val m = parts.getOrNull(1)?.toIntOrNull()
    if (y != null && m != null) "${spanishMonthName(m)} $y" else yearMonthKey
  }

  Column(modifier = Modifier.fillMaxSize()) {
    TopAppBar(
      title = {
        Column {
          Text(titleLabel)
          Text(
            text = "${photos.size} fotos · ${formatBytes(photos.sumOf { it.sizeBytes })}",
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

    FilledTonalButton(
      onClick = { onMoveToPhysicalFolder(yearMonthKey) },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      shape = RoundedCornerShape(12.dp),
    ) {
      Icon(imageVector = Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text("Mover a carpeta Pictures/FotoOrden/Fechas/$yearMonthKey")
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
