package com.carloshardev.fotoorden.ml

import com.carloshardev.fotoorden.data.db.EmbeddingCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceClustererTest {

  @Test
  fun embeddingCodec_roundTripsFloatArray() {
    val original = floatArrayOf(0.125f, -0.5f, 0.999f, 0f, -1.2345f)
    val bytes = EmbeddingCodec.encode(original)
    val decoded = EmbeddingCodec.decode(bytes)
    assertEquals(original.size, decoded.size)
    for (i in original.indices) {
      assertEquals(original[i], decoded[i], 1e-6f)
    }
  }

  @Test
  fun cosineSimilarity_returnsOneForIdenticalVectorsAndZeroForOrthogonal() {
    val a = floatArrayOf(1f, 0f, 0f, 0f)
    val b = floatArrayOf(0f, 1f, 0f, 0f)
    assertEquals(1f, FaceClusterer.cosineSimilarity(a, a), 1e-5f)
    assertEquals(0f, FaceClusterer.cosineSimilarity(a, b), 1e-5f)
  }

  @Test
  fun findBestCluster_matchesClosestClusterAboveThreshold() {
    val clusters = listOf(
      ClusterCentroid(1L, FaceClusterer.l2Normalize(floatArrayOf(1f, 0.1f, 0f)), 3),
      ClusterCentroid(2L, FaceClusterer.l2Normalize(floatArrayOf(0f, 1f, 0.1f)), 2),
    )

    val nearFirst = FaceClusterer.findBestCluster(
      embedding = floatArrayOf(0.98f, 0.12f, 0.02f),
      clusters = clusters,
      threshold = 0.80f,
    )
    assertNotNull(nearFirst)
    assertEquals(1L, nearFirst!!.clusterId)

    val unrelated = FaceClusterer.findBestCluster(
      embedding = floatArrayOf(0f, 0f, 1f),
      clusters = clusters,
      threshold = 0.80f,
    )
    assertNull(unrelated)
  }

  @Test
  fun clusterAll_groupsSameFacesAndSeparatesDifferentPeople() {
    val personA1 = FaceNode(1L, 101L, floatArrayOf(1.0f, 0.05f, 0.0f, 0.0f))
    val personA2 = FaceNode(2L, 102L, floatArrayOf(0.95f, 0.12f, 0.02f, 0.0f))
    val personA3 = FaceNode(3L, 103L, floatArrayOf(0.98f, -0.04f, 0.01f, 0.0f))

    val personB1 = FaceNode(4L, 104L, floatArrayOf(0.0f, 1.0f, 0.05f, 0.0f))
    val personB2 = FaceNode(5L, 105L, floatArrayOf(0.05f, 0.96f, -0.02f, 0.0f))

    val personC1 = FaceNode(6L, 106L, floatArrayOf(0.0f, 0.0f, 0.0f, 1.0f))

    val groups = FaceClusterer.clusterAll(
      faces = listOf(personA1, personB1, personA2, personC1, personB2, personA3),
      threshold = 0.80f,
    )

    assertEquals(3, groups.size)
    assertEquals(setOf(1L, 2L, 3L), groups[0].faceIds.toSet())
    assertEquals(setOf(4L, 5L), groups[1].faceIds.toSet())
    assertEquals(setOf(6L), groups[2].faceIds.toSet())

    // Centroids should be L2-normalized
    for (g in groups) {
      val selfSim = FaceClusterer.cosineSimilarity(g.centroid, g.centroid)
      assertTrue(selfSim > 0.999f)
    }
  }

  @Test
  fun findMergeSuggestions_ranksSimilarClustersAndRespectsDismissedPairs() {
    val clusters = listOf(
      ClusterCentroid(1L, FaceClusterer.l2Normalize(floatArrayOf(1f, 0.2f, 0f)), 5),
      ClusterCentroid(2L, FaceClusterer.l2Normalize(floatArrayOf(0.8f, 0.6f, 0f)), 3),
      ClusterCentroid(3L, FaceClusterer.l2Normalize(floatArrayOf(0f, 0f, 1f)), 4),
    )

    val suggestions = FaceClusterer.findMergeSuggestions(
      clusters = clusters,
      dismissedPairs = emptySet(),
      minSimilarity = 0.50f,
    )
    assertEquals(1, suggestions.size)
    assertEquals(1L, suggestions[0].personAId)
    assertEquals(2L, suggestions[0].personBId)
    assertTrue(suggestions[0].similarity > 0.80f)

    val afterDismiss = FaceClusterer.findMergeSuggestions(
      clusters = clusters,
      dismissedPairs = setOf(1L to 2L),
      minSimilarity = 0.50f,
    )
    assertEquals(0, afterDismiss.size)
  }
}
