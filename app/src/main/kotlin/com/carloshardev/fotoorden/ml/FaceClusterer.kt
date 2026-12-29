package com.carloshardev.fotoorden.ml

import kotlin.math.sqrt

data class ClusterCentroid(
  val clusterId: Long,
  val embedding: FloatArray,
  val faceCount: Int,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ClusterCentroid) return false
    return clusterId == other.clusterId &&
      embedding.contentEquals(other.embedding) &&
      faceCount == other.faceCount
  }

  override fun hashCode(): Int {
    var result = clusterId.hashCode()
    result = 31 * result + embedding.contentHashCode()
    result = 31 * result + faceCount
    return result
  }
}

data class FaceNode(
  val faceId: Long,
  val photoId: Long,
  val embedding: FloatArray,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is FaceNode) return false
    return faceId == other.faceId &&
      photoId == other.photoId &&
      embedding.contentEquals(other.embedding)
  }

  override fun hashCode(): Int {
    var result = faceId.hashCode()
    result = 31 * result + photoId.hashCode()
    result = 31 * result + embedding.contentHashCode()
    return result
  }
}

data class ClusteredGroup(
  val faceIds: List<Long>,
  val centroid: FloatArray,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ClusteredGroup) return false
    return faceIds == other.faceIds && centroid.contentEquals(other.centroid)
  }

  override fun hashCode(): Int {
    var result = faceIds.hashCode()
    result = 31 * result + centroid.contentHashCode()
    return result
  }
}

/**
 * Pure-Kotlin face embedding math and clustering engine.
 * Uses L2-normalized vectors and cosine similarity for both incremental matching
 * and full agglomerative/centroid reclustering.
 */
object FaceClusterer {

  fun l2Normalize(vector: FloatArray): FloatArray {
    if (vector.isEmpty()) return vector
    var normSq = 0.0
    for (v in vector) {
      normSq += (v * v).toDouble()
    }
    val norm = sqrt(normSq).toFloat()
    if (norm <= 1e-8f) return vector.copyOf()
    return FloatArray(vector.size) { i -> vector[i] / norm }
  }

  fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
    if (a.isEmpty() || b.isEmpty() || a.size != b.size) return -1f
    var dot = 0.0
    var normA = 0.0
    var normB = 0.0
    for (i in a.indices) {
      val va = a[i].toDouble()
      val vb = b[i].toDouble()
      dot += va * vb
      normA += va * va
      normB += vb * vb
    }
    val denom = sqrt(normA * normB)
    if (denom <= 1e-8) return -1f
    return (dot / denom).toFloat().coerceIn(-1f, 1f)
  }

  fun computeCentroid(vectors: List<FloatArray>): FloatArray {
    if (vectors.isEmpty()) return FloatArray(0)
    val dim = vectors.first().size
    val sum = DoubleArray(dim)
    var validCount = 0
    for (vec in vectors) {
      if (vec.size != dim) continue
      for (i in 0 until dim) {
        sum[i] += vec[i].toDouble()
      }
      validCount++
    }
    if (validCount == 0) return FloatArray(dim)
    val avg = FloatArray(dim) { i -> (sum[i] / validCount).toFloat() }
    return l2Normalize(avg)
  }

  fun updateRunningCentroid(
    currentCentroid: FloatArray,
    currentCount: Int,
    newEmbedding: FloatArray,
  ): FloatArray {
    if (currentCentroid.isEmpty() || currentCentroid.size != newEmbedding.size || currentCount <= 0) {
      return l2Normalize(newEmbedding)
    }
    val updated = FloatArray(currentCentroid.size) { i ->
      (currentCentroid[i] * currentCount + newEmbedding[i]) / (currentCount + 1)
    }
    return l2Normalize(updated)
  }

  /**
   * Finds the closest existing person cluster whose cosine similarity meets [threshold].
   */
  fun findBestCluster(
    embedding: FloatArray,
    clusters: List<ClusterCentroid>,
    threshold: Float,
  ): ClusterCentroid? {
    val normalized = l2Normalize(embedding)
    var bestCluster: ClusterCentroid? = null
    var bestScore = threshold
    for (cluster in clusters) {
      val sim = cosineSimilarity(normalized, cluster.embedding)
      if (sim >= bestScore) {
        bestScore = sim
        bestCluster = cluster
      }
    }
    return bestCluster
  }

  /**
   * Full centroid-linkage clustering across all detected faces.
   * Assigns each face to the highest-similarity group above [threshold] and refines centroids,
   * followed by a second merge pass for centroids that drifted closer than [threshold].
   */
  fun clusterAll(
    faces: List<FaceNode>,
    threshold: Float,
  ): List<ClusteredGroup> {
    if (faces.isEmpty()) return emptyList()

    class MutableGroup(
      val members: MutableList<FaceNode>,
      var centroid: FloatArray,
    )

    val groups = ArrayList<MutableGroup>()

    for (face in faces) {
      val norm = l2Normalize(face.embedding)
      var bestIdx = -1
      var bestSim = threshold

      for (i in groups.indices) {
        val sim = cosineSimilarity(norm, groups[i].centroid)
        if (sim >= bestSim) {
          bestSim = sim
          bestIdx = i
        }
      }

      if (bestIdx >= 0) {
        val g = groups[bestIdx]
        g.members.add(face)
        g.centroid = computeCentroid(g.members.map { it.embedding })
      } else {
        groups.add(MutableGroup(mutableListOf(face), norm))
      }
    }

    // Second pass: merge any two groups whose refined centroids are closer than threshold
    var merged = true
    while (merged && groups.size > 1) {
      merged = false
      var mergeA = -1
      var mergeB = -1
      var bestPairSim = threshold

      for (i in 0 until groups.size) {
        for (j in i + 1 until groups.size) {
          val sim = cosineSimilarity(groups[i].centroid, groups[j].centroid)
          if (sim >= bestPairSim) {
            bestPairSim = sim
            mergeA = i
            mergeB = j
          }
        }
      }

      if (mergeA >= 0 && mergeB >= 0) {
        val target = groups[mergeA]
        val source = groups.removeAt(mergeB)
        target.members.addAll(source.members)
        target.centroid = computeCentroid(target.members.map { it.embedding })
        merged = true
      }
    }

    return groups
      .sortedByDescending { it.members.size }
      .map { g ->
        ClusteredGroup(
          faceIds = g.members.map { it.faceId },
          centroid = g.centroid,
        )
      }
  }

  /**
   * Finds pairs of distinct person clusters that look visually similar (above [minSimilarity])
   * and have not been dismissed by the user, sorted from highest similarity to lowest.
   */
  fun findMergeSuggestions(
    clusters: List<ClusterCentroid>,
    dismissedPairs: Set<Pair<Long, Long>> = emptySet(),
    minSimilarity: Float = 0.44f,
    maxSuggestions: Int = 20,
  ): List<MergeSuggestionPair> {
    if (clusters.size < 2) return emptyList()
    val candidates = ArrayList<MergeSuggestionPair>()

    for (i in 0 until clusters.size) {
      for (j in i + 1 until clusters.size) {
        val a = clusters[i]
        val b = clusters[j]
        val orderedPair = if (a.clusterId < b.clusterId) {
          a.clusterId to b.clusterId
        } else {
          b.clusterId to a.clusterId
        }
        if (orderedPair in dismissedPairs) continue

        val sim = cosineSimilarity(a.embedding, b.embedding)
        if (sim >= minSimilarity) {
          candidates.add(
            MergeSuggestionPair(
              personAId = orderedPair.first,
              personBId = orderedPair.second,
              similarity = sim,
            ),
          )
        }
      }
    }

    return candidates
      .sortedByDescending { it.similarity }
      .take(maxSuggestions)
  }
}

data class MergeSuggestionPair(
  val personAId: Long,
  val personBId: Long,
  val similarity: Float,
)
