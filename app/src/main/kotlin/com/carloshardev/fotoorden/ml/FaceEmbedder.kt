package com.carloshardev.fotoorden.ml

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

interface FaceEmbedder : Closeable {
  val engineName: String
  val isDeepModelActive: Boolean
  val recommendedThreshold: Float
  fun embed(faceBitmap: Bitmap): FloatArray
}

/**
 * On-device face embedder:
 * 1) Automatically loads `assets/mobilefacenet.tflite` or `assets/facenet.tflite` with TensorFlow Lite
 *    if present in the APK (adapting dynamically to any [1, H, W, 3] -> [1, D] model).
 * 2) Falls back seamlessly to a deterministic 128-dim aligned spatial-color-gradient face descriptor
 *    so face clustering works out-of-the-box even without a bundled .tflite asset.
 */
class HybridFaceEmbedder(context: Context) : FaceEmbedder {

  private val interpreter: Interpreter?
  private val inputWidth: Int
  private val inputHeight: Int
  private val outputDim: Int
  private val loadedModelFile: String?

  override val isDeepModelActive: Boolean
    get() = interpreter != null

  override val engineName: String
    get() = if (loadedModelFile != null) {
      "TFLite ($loadedModelFile · ${outputDim}D)"
    } else {
      "Descriptor facial local (128D · añade mobilefacenet.tflite para máxima precisión)"
    }

  override val recommendedThreshold: Float
    get() = if (isDeepModelActive) 0.64f else 0.86f

  init {
    val candidates = listOf("mobilefacenet.tflite", "facenet.tflite", "face_embedding.tflite")
    var foundInterpreter: Interpreter? = null
    var foundName: String? = null
    var inW = 112
    var inH = 112
    var outD = 128

    for (assetName in candidates) {
      val loaded = loadAssetByteBuffer(context, assetName) ?: continue
      val created = runCatching {
        val options = Interpreter.Options().apply {
          numThreads = Runtime.getRuntime().availableProcessors().coerceIn(4, 6)
          useXNNPACK = true
        }
        Interpreter(loaded, options)
      }.getOrNull()

      if (created != null) {
        val inShape = created.getInputTensor(0).shape()
        val outShape = created.getOutputTensor(0).shape()
        if (inShape.size == 4 && outShape.size >= 2) {
          inH = inShape[1]
          inW = inShape[2]
          outD = outShape.last()
          foundInterpreter = created
          foundName = assetName
          break
        } else {
          created.close()
        }
      }
    }

    interpreter = foundInterpreter
    loadedModelFile = foundName
    inputWidth = inW
    inputHeight = inH
    outputDim = outD
  }

  override fun embed(faceBitmap: Bitmap): FloatArray {
    val tflite = interpreter
    if (tflite != null) {
      return runTfliteEmbedding(tflite, faceBitmap)
    }
    return computeCompactFaceDescriptor(faceBitmap)
  }

  private fun runTfliteEmbedding(tflite: Interpreter, faceBitmap: Bitmap): FloatArray {
    val resized = Bitmap.createScaledBitmap(faceBitmap, inputWidth, inputHeight, true)
    val pixels = IntArray(inputWidth * inputHeight)
    resized.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)
    if (resized !== faceBitmap) {
      resized.recycle()
    }

    val inputBuffer = ByteBuffer
      .allocateDirect(4 * inputWidth * inputHeight * 3)
      .order(ByteOrder.nativeOrder())

    for (p in pixels) {
      val r = ((p shr 16) and 0xFF)
      val g = ((p shr 8) and 0xFF)
      val b = (p and 0xFF)
      inputBuffer.putFloat((r - 127.5f) / 128.0f)
      inputBuffer.putFloat((g - 127.5f) / 128.0f)
      inputBuffer.putFloat((b - 127.5f) / 128.0f)
    }
    inputBuffer.rewind()

    val output = Array(1) { FloatArray(outputDim) }
    synchronized(tflite) {
      tflite.run(inputBuffer, output)
    }
    return FaceClusterer.l2Normalize(output[0])
  }

  /**
   * 128-dim lightweight appearance descriptor on an aligned 32x32 face crop:
   * - 4x4 spatial cells x 4 channels (mean luminance, mean R-G, mean B-Y, edge strength) = 64 dims
   * - 8x8 coarse luminance structural profile = 64 dims
   */
  private fun computeCompactFaceDescriptor(faceBitmap: Bitmap): FloatArray {
    val size = 32
    val resized = Bitmap.createScaledBitmap(faceBitmap, size, size, true)
    val pixels = IntArray(size * size)
    resized.getPixels(pixels, 0, size, 0, 0, size, size)
    if (resized !== faceBitmap) {
      resized.recycle()
    }

    val lum = FloatArray(size * size)
    val rg = FloatArray(size * size)
    val by = FloatArray(size * size)

    var globalLumSum = 0f
    for (i in pixels.indices) {
      val p = pixels[i]
      val r = ((p shr 16) and 0xFF) / 255f
      val g = ((p shr 8) and 0xFF) / 255f
      val b = (p and 0xFF) / 255f
      val y = 0.299f * r + 0.587f * g + 0.114f * b
      lum[i] = y
      rg[i] = r - g
      by[i] = b - 0.5f * (r + g)
      globalLumSum += y
    }
    val globalMeanLum = globalLumSum / pixels.size

    val features = FloatArray(128)
    var outIdx = 0

    // 4x4 spatial grid (cell = 8x8 pixels) -> 64 dims
    for (gy in 0 until 4) {
      for (gx in 0 until 4) {
        var sumL = 0f
        var sumRg = 0f
        var sumBy = 0f
        var sumEdge = 0f
        var count = 0

        for (y in gy * 8 until (gy + 1) * 8) {
          for (x in gx * 8 until (gx + 1) * 8) {
            val idx = y * size + x
            sumL += (lum[idx] - globalMeanLum)
            sumRg += rg[idx]
            sumBy += by[idx]
            if (x + 1 < size && y + 1 < size) {
              val dx = abs(lum[idx + 1] - lum[idx])
              val dy = abs(lum[idx + size] - lum[idx])
              sumEdge += dx + dy
            }
            count++
          }
        }

        features[outIdx++] = sumL / count
        features[outIdx++] = (sumRg / count) * 1.5f
        features[outIdx++] = (sumBy / count) * 1.5f
        features[outIdx++] = (sumEdge / count) * 2.0f
      }
    }

    // 8x8 structural luminance profile (cell = 4x4 pixels) -> 64 dims
    for (gy in 0 until 8) {
      for (gx in 0 until 8) {
        var sumL = 0f
        for (y in gy * 4 until (gy + 1) * 4) {
          for (x in gx * 4 until (gx + 1) * 4) {
            sumL += (lum[y * size + x] - globalMeanLum)
          }
        }
        features[outIdx++] = sumL / 16f
      }
    }

    return FaceClusterer.l2Normalize(features)
  }

  private fun loadAssetByteBuffer(context: Context, assetName: String): ByteBuffer? {
    return runCatching {
      context.assets.open(assetName).use { input ->
        val bytes = input.readBytes()
        ByteBuffer.allocateDirect(bytes.size)
          .order(ByteOrder.nativeOrder())
          .apply {
            put(bytes)
            rewind()
          }
      }
    }.getOrNull()
  }

  override fun close() {
    interpreter?.close()
  }
}
