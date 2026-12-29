package com.carloshardev.fotoorden.ml

import com.carloshardev.fotoorden.data.db.ReviewCategory
import com.carloshardev.fotoorden.data.db.ReviewStatus
import com.carloshardev.fotoorden.data.media.MediaStoreScanner
import com.carloshardev.fotoorden.data.media.PhysicalFolderOrganizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimalAndContentClassifierTest {

  @Test
  fun photoWithFace_neverGoesToReviewAndDelete() {
    val result = AnimalAndContentClassifier.classify(
      faceCount = 1,
      labels = listOf(LabelHit("Text", 0.95f)),
      isScreenshot = true,
      sharpnessScore = 10f,
    )
    assertEquals(ReviewCategory.NONE, result.reviewCategory)
    assertEquals(ReviewStatus.NONE, result.reviewStatus)
  }

  @Test
  fun photoWithPet_isProtectedFromReviewAndDelete() {
    val result = AnimalAndContentClassifier.classify(
      faceCount = 0,
      labels = listOf(LabelHit("Dog", 0.88f), LabelHit("Grass", 0.72f)),
      isScreenshot = false,
      sharpnessScore = 120f,
    )
    assertTrue(result.hasAnimal)
    assertEquals(listOf("Dog"), result.animalLabels)
    assertEquals(ReviewCategory.NONE, result.reviewCategory)
    assertEquals(ReviewStatus.NONE, result.reviewStatus)
  }

  @Test
  fun screenshotWithoutPeopleOrAnimals_goesToScreenshotReview() {
    val result = AnimalAndContentClassifier.classify(
      faceCount = 0,
      labels = listOf(LabelHit("Screenshot", 0.91f), LabelHit("Text", 0.85f)),
      isScreenshot = true,
      sharpnessScore = 95f,
    )
    assertFalse(result.hasAnimal)
    assertEquals(ReviewCategory.SCREENSHOT, result.reviewCategory)
    assertEquals(ReviewStatus.PENDING, result.reviewStatus)
  }

  @Test
  fun documentWithoutPeopleOrAnimals_goesToDocumentReview() {
    val result = AnimalAndContentClassifier.classify(
      faceCount = 0,
      labels = listOf(LabelHit("Paper", 0.80f), LabelHit("Receipt", 0.76f)),
      isScreenshot = false,
      sharpnessScore = 110f,
    )
    assertTrue(result.isDocumentOrReceipt)
    assertEquals(ReviewCategory.DOCUMENT, result.reviewCategory)
    assertEquals(ReviewStatus.PENDING, result.reviewStatus)
  }

  @Test
  fun blurryNonLivingPhoto_goesToBlurryReview() {
    val result = AnimalAndContentClassifier.classify(
      faceCount = 0,
      labels = listOf(LabelHit("Table", 0.70f)),
      isScreenshot = false,
      sharpnessScore = 18f,
    )
    assertTrue(result.isBlurry)
    assertEquals(ReviewCategory.BLURRY, result.reviewCategory)
    assertEquals(ReviewStatus.PENDING, result.reviewStatus)
  }

  @Test
  fun randomObjectPhoto_goesToOtherNonLivingReview() {
    val result = AnimalAndContentClassifier.classify(
      faceCount = 0,
      labels = listOf(LabelHit("Chair", 0.81f), LabelHit("Room", 0.68f)),
      isScreenshot = false,
      sharpnessScore = 140f,
    )
    assertFalse(result.hasAnimal)
    assertFalse(result.isBlurry)
    assertEquals(ReviewCategory.OTHER_NON_LIVING, result.reviewCategory)
    assertEquals(ReviewStatus.PENDING, result.reviewStatus)
  }

  @Test
  fun folderSanitizerAndScreenshotDetector_behaveSafely() {
    assertEquals(
      "Personas/Mama_Jose",
      PhysicalFolderOrganizer.personSubfolder("Mamá / José!!"),
    )
    assertEquals(
      "Fechas/2026-12",
      PhysicalFolderOrganizer.dateSubfolder("2026-12"),
    )
    assertTrue(
      MediaStoreScanner.isLikelyScreenshot(
        displayName = "Screenshot_20261229.png",
        relativePath = "Pictures/Screenshots/",
        bucketName = "Screenshots",
      ),
    )
    assertFalse(
      MediaStoreScanner.isLikelyScreenshot(
        displayName = "IMG_20261229_102200.jpg",
        relativePath = "DCIM/Camera/",
        bucketName = "Camera",
      ),
    )
  }
}
