package com.carloshardev.fotoorden.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carloshardev.fotoorden.data.db.LibraryStats
import com.carloshardev.fotoorden.ui.formatBytes
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
  stats: LibraryStats,
  engineName: String,
  similarityThreshold: Float,
  isScanning: Boolean,
  isReclustering: Boolean,
  onThresholdChange: (Float) -> Unit,
  onReclusterNow: () -> Unit,
  onStartScan: () -> Unit,
  onResetAndRescan: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Summary stats card
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Text(
          text = "Resumen de tu galería",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(12.dp))
        StatRow("Fotos encontradas", "${stats.totalPhotos}")
        StatRow("Fotos analizadas por IA local", "${stats.analyzedPhotos}")
        StatRow("Con personas detectadas", "${stats.photosWithPeople}")
        StatRow("Con mascotas o animales", "${stats.photosWithAnimals}")
        StatRow(
          "Pendientes en \"Revisa y borra\"",
          "${stats.reviewPendingCount} (${formatBytes(stats.reviewPendingBytes)})",
        )
      }
    }

    // Face clustering sensitivity
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.AutoFixHigh,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Agrupación de caras",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Similitud mínima: ${(similarityThreshold * 100).roundToInt()}%",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Más alto = más estricto (evita mezclar personas distintas). Más bajo = agrupa más fotos de la misma persona con distinta luz o ángulo.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
          value = similarityThreshold,
          onValueChange = onThresholdChange,
          valueRange = 0.50f..0.95f,
        )
        FilledTonalButton(
          onClick = onReclusterNow,
          enabled = !isReclustering && !isScanning,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
        ) {
          if (isReclustering) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Reagrupando caras...")
          } else {
            Text("Reagrupar caras con este ajuste")
          }
        }
      }
    }

    // ML Engine & privacy card
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Memory,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Motor de IA local",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = engineName,
          style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Detección de caras y animales: Google ML Kit On-Device.\nCarpetas físicas: Pictures/FotoOrden/ (con respaldo automático en álbumes virtuales si el sistema restringe el movimiento).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Scan controls
    Button(
      onClick = onStartScan,
      enabled = !isScanning,
      modifier = Modifier.fillMaxWidth().height(48.dp),
      shape = RoundedCornerShape(12.dp),
    ) {
      Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text("Escanear fotos nuevas")
    }

    OutlinedButton(
      onClick = onResetAndRescan,
      enabled = !isScanning && !isReclustering,
      modifier = Modifier.fillMaxWidth().height(48.dp),
      shape = RoundedCornerShape(12.dp),
    ) {
      Icon(imageVector = Icons.Rounded.RestartAlt, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text("Reanalizar toda la galería desde cero")
    }
  }
}

@Composable
private fun StatRow(label: String, value: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
    )
  }
}
