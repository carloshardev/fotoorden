package com.carloshardev.fotoorden.ml

import android.graphics.Bitmap
import com.carloshardev.fotoorden.data.db.ReviewCategory
import com.carloshardev.fotoorden.data.db.ReviewStatus
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class LabelHit(
  val text: String,
  val confidence: Float,
)

data class ContentClassification(
  val hasAnimal: Boolean,
  val animalLabels: List<String>,
  val isDocumentOrReceipt: Boolean,
  val isBlurry: Boolean,
  val sharpnessScore: Float,
  val reviewCategory: ReviewCategory,
  val reviewStatus: ReviewStatus,
)

object AnimalAndContentClassifier {

  private val ANIMAL_KEYWORDS = setOf(
    "animal",
    "pet",
    "dog",
    "puppy",
    "canine",
    "cat",
    "kitten",
    "feline",
    "bird",
    "parrot",
    "pigeon",
    "duck",
    "goose",
    "swan",
    "eagle",
    "owl",
    "chicken",
    "rooster",
    "poultry",
    "horse",
    "pony",
    "donkey",
    "cow",
    "cattle",
    "bull",
    "sheep",
    "lamb",
    "goat",
    "pig",
    "rabbit",
    "bunny",
    "hamster",
    "guinea pig",
    "ferret",
    "squirrel",
    "mouse",
    "rat",
    "hedgehog",
    "fish",
    "goldfish",
    "aquarium",
    "turtle",
    "tortoise",
    "lizard",
    "iguana",
    "gecko",
    "snake",
    "reptile",
    "frog",
    "amphibian",
    "insect",
    "butterfly",
    "bee",
    "mammal",
    "wildlife",
    "fauna",
    "livestock",
    "bear",
    "deer",
    "fox",
    "wolf",
    "lion",
    "tiger",
    "elephant",
    "giraffe",
    "monkey",
    "ape",
    "dolphin",
    "whale",
    "seal",
    "penguin",
    "zoo",
  )

  private val DOCUMENT_KEYWORDS = setOf(
    "paper",
    "paper product",
    "document",
    "receipt",
    "invoice",
    "text",
    "font",
    "screenshot",
    "poster",
    "flyer",
    "handwriting",
    "menu",
    "newspaper",
    "magazine",
    "whiteboard",
    "webpage",
    "diagram",
    "chart",
    "barcode",
    "qr code",
  )

  const val DEFAULT_ANIMAL_CONFIDENCE = 0.55f
  const val DEFAULT_DOCUMENT_CONFIDENCE = 0.65f
  const val DEFAULT_BLUR_SHARPNESS_THRESHOLD = 38f

  fun classify(
    faceCount: Int,
    labels: List<LabelHit>,
    isScreenshot: Boolean,
    sharpnessScore: Float,
    blurThreshold: Float = DEFAULT_BLUR_SHARPNESS_THRESHOLD,
  ): ContentClassification {
    val animalMatches = labels
      .filter { it.confidence >= DEFAULT_ANIMAL_CONFIDENCE && isAnimalLabel(it.text) }
      .map { it.text }
      .distinct()

    val hasAnimal = animalMatches.isNotEmpty()

    val isDocument = labels.any {
      it.confidence >= DEFAULT_DOCUMENT_CONFIDENCE && isDocumentLabel(it.text)
    }

    val isBlurry = !isScreenshot && sharpnessScore > 0f && sharpnessScore < blurThreshold

    val (category, status) = if (faceCount > 0 || hasAnimal) {
      ReviewCategory.NONE to ReviewStatus.NONE
    } else {
      val cat = when {
        isScreenshot -> ReviewCategory.SCREENSHOT
        isDocument -> ReviewCategory.DOCUMENT
        isBlurry -> ReviewCategory.BLURRY
        else -> ReviewCategory.OTHER_NON_LIVING
      }
      cat to ReviewStatus.PENDING
    }

    return ContentClassification(
      hasAnimal = hasAnimal,
      animalLabels = animalMatches,
      isDocumentOrReceipt = isDocument,
      isBlurry = isBlurry,
      sharpnessScore = sharpnessScore,
      reviewCategory = category,
      reviewStatus = status,
    )
  }

  fun isAnimalLabel(label: String): Boolean {
    val normalized = label.trim().lowercase(Locale.ROOT)
    if (normalized in ANIMAL_KEYWORDS) return true
    val tokens = normalized.split(" ", "-", "/")
    return tokens.any { it in ANIMAL_KEYWORDS }
  }

  fun isDocumentLabel(label: String): Boolean {
    val normalized = label.trim().lowercase(Locale.ROOT)
    if (normalized in DOCUMENT_KEYWORDS) return true
    return DOCUMENT_KEYWORDS.any { kw -> kw.length >= 5 && normalized.contains(kw) }
  }

  /**
   * Computes a fast 3x3 Laplacian variance sharpness metric on a downscaled grayscale copy.
   * Lower values indicate blurrier images.
   */
  fun computeSharpnessScore(bitmap: Bitmap): Float {
    val maxDim = 256
    val scale = min(1f, maxDim.toFloat() / max(bitmap.width, bitmap.height).coerceAtLeast(1))
    val w = (bitmap.width * scale).toInt().coerceAtLeast(3)
    val h = (bitmap.height * scale).toInt().coerceAtLeast(3)

    val resized = if (w == bitmap.width && h == bitmap.height) {
      bitmap
    } else {
      Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    val pixels = IntArray(w * h)
    resized.getPixels(pixels, 0, w, 0, 0, w, h)
    if (resized !== bitmap) {
      resized.recycle()
    }

    val gray = FloatArray(w * h)
    for (i in pixels.indices) {
      val p = pixels[i]
      val r = (p shr 16) and 0xFF
      val g = (p shr 8) and 0xFF
      val b = p and 0xFF
      gray[i] = 0.299f * r + 0.587f * g + 0.114f * b
    }

    var sum = 0.0
    var sumSq = 0.0
    var count = 0

    for (y in 1 until h - 1) {
      val rowOffset = y * w
      for (x in 1 until w - 1) {
        val idx = rowOffset + x
        val lap = (
          gray[idx - w] +
            gray[idx + w] +
            gray[idx - 1] +
            gray[idx + 1] -
            4f * gray[idx]
          ).toDouble()
        sum += lap
        sumSq += lap * lap
        count++
      }
    }

    if (count == 0) return 0f
    val mean = sum / count
    val variance = (sumSq / count) - (mean * mean)
    return variance.coerceAtLeast(0.0).toFloat()
  }
}
