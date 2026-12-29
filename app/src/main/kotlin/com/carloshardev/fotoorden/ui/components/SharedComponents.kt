package com.carloshardev.fotoorden.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.carloshardev.fotoorden.data.ScanProgressState
import com.carloshardev.fotoorden.data.db.PhotoEntity
import com.carloshardev.fotoorden.ui.formatBytes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PermissionOnboardingScreen(
  onGrantPermissions: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      modifier = Modifier.size(84.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Rounded.PhotoLibrary,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(44.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(24.dp))

    Text(
      text = "Ordena tus fotos en privado",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "FotoOrden agrupa automáticamente tus fotos por caras de personas, por fechas y aparta las que no tienen personas ni animales para que las revises y borres en segundos.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(20.dp))

    Card(
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
      shape = RoundedCornerShape(16.dp),
    ) {
      Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = "100% local en tu móvil. Ninguna foto ni cara sale de tu dispositivo.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }

    Spacer(modifier = Modifier.height(28.dp))

    Button(
      onClick = onGrantPermissions,
      modifier = Modifier
        .fillMaxWidth()
        .height(52.dp),
      shape = RoundedCornerShape(14.dp),
    ) {
      Text(
        text = "Permitir acceso a la galería",
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

@Composable
fun ScanProgressBanner(
  progress: ScanProgressState,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!progress.isRunning) return

  Card(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer,
    ),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = progress.phase.ifBlank { "Analizando fotos..." },
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (progress.total > 0) {
          Text(
            text = "${progress.processed}/${progress.total}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        IconButton(
          onClick = onCancel,
          modifier = Modifier.size(32.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Stop,
            contentDescription = "Pausar análisis",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
      if (progress.total > 0) {
        LinearProgressIndicator(
          progress = { (progress.processed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) },
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        )
      } else {
        LinearProgressIndicator(
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        )
      }
    }
  }
}

@Composable
fun PhotoGridTile(
  photo: PhotoEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  badgeText: String? = null,
) {
  Box(
    modifier = modifier
      .aspectRatio(1f)
      .clip(RoundedCornerShape(8.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant)
      .clickable(onClick = onClick),
  ) {
    AsyncImage(
      model = Uri.parse(photo.contentUri),
      contentDescription = photo.displayName,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )

    if (selected) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
      )
    }

    if (badgeText != null) {
      Surface(
        color = Color.Black.copy(alpha = 0.62f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(5.dp),
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun PhotoInspectorDialog(
  photo: PhotoEntity,
  onDismiss: () -> Unit,
  onQueueForTrash: (Long) -> Unit,
) {
  val dateStr = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.forLanguageTag("es-ES"))
    .format(Date(photo.dateTakenMillis))

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = Color.Black,
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Cerrar",
              tint = Color.White,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = photo.displayName,
              color = Color.White,
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "$dateStr · ${formatBytes(photo.sizeBytes)}",
              color = Color.White.copy(alpha = 0.72f),
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }

        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          AsyncImage(
            model = Uri.parse(photo.contentUri),
            contentDescription = photo.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        }

        Surface(
          color = Color(0xFF151920),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = photo.relativePath.ifBlank { photo.bucketName.ifBlank { "Galería" } },
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            val aiSummary = buildList {
              if (photo.faceCount > 0) add("${photo.faceCount} cara(s)")
              if (photo.hasAnimal) add("Animal: ${photo.animalLabels}")
              if (photo.isScreenshot) add("Captura")
              if (photo.isDocumentOrReceipt) add("Documento/texto")
              if (photo.isBlurry) add("Borrosa")
              if (photo.topLabels.isNotBlank()) add("IA: ${photo.topLabels}")
            }.joinToString(" · ")
            if (aiSummary.isNotBlank()) {
              Text(
                text = aiSummary,
                color = Color.White.copy(alpha = 0.65f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(10.dp))
            }
            OutlinedButton(
              onClick = {
                onQueueForTrash(photo.mediaStoreId)
                onDismiss()
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = Color(0xFFFF8A7A),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Añadir a la cola de papelera",
                color = Color(0xFFFF8A7A),
              )
            }
          }
        }
      }
    }
  }
}
