package com.example.dragonfruitdetector

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.core.graphics.scale
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DragonFruitRipenessAnalyzer(
    private val interpreter: Interpreter,
    private val labels: List<String>,
    private val onResults: (List<DragonFruitDetection>) -> Unit
) : ImageAnalysis.Analyzer {

    var onFrameAnalyzed: ((List<DragonFruitDetection>, Int, Int) -> Unit)? = null

    private var inputImageSize = 640
    private val pixelSize = 3
    private var isNCHW = false

    private val confidenceThreshold = 0.30f
    private val iouThreshold = 0.35f

    init {
        try {
            val inputTensor = interpreter.getInputTensor(0)
            val inputShape = inputTensor.shape()
            if (inputShape[1] == 3) {
                isNCHW = true
                inputImageSize = inputShape[2]
            } else {
                isNCHW = false
                inputImageSize = inputShape[1]
            }
        } catch (e: Exception) {
            Log.e("DragonFruit", "Init error: ${e.message}")
        }
    }

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        if (imageProxy.image == null) {
            imageProxy.close()
            return
        }

        try {
            val rawBitmap = imageProxy.toBitmap()
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees
            val bitmap = if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            } else {
                rawBitmap
            }

            // Letterbox to preserve true 1:1 fruit proportions inside the 640x640 input
            val size = maxOf(bitmap.width, bitmap.height)
            val padX = (size - bitmap.width) / 2f
            val padY = (size - bitmap.height) / 2f

            val squaredBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(squaredBitmap)
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(bitmap, padX, padY, null)

            val resized = squaredBitmap.scale(inputImageSize, inputImageSize, true)
            val inputBuffer = convertBitmapToByteBuffer(resized)

            val shape = interpreter.getOutputTensor(0).shape()
            val numChannels = shape[1]
            val numAnchors = shape[2]

            val candidateDetections = mutableListOf<DragonFruitDetection>()
            val out = Array(1) { Array(numChannels) { FloatArray(numAnchors) } }

            inputBuffer.rewind()
            interpreter.run(inputBuffer, out)

            for (i in 0 until numAnchors) {
                var maxScore = 0f
                var classIdx = -1

                for (c in 4 until numChannels) {
                    val score = out[0][c][i]
                    if (score > maxScore) {
                        maxScore = score
                        classIdx = c - 4
                    }
                }

                if (maxScore > confidenceThreshold && classIdx != -1) {
                    val labelName = labels.getOrElse(classIdx) { "Fruit" }.uppercase()

                    val cx = out[0][0][i]
                    val cy = out[0][1][i]
                    val w = out[0][2][i]
                    val h = out[0][3][i]

                    val nx = if (cx > 2.0f) cx / inputImageSize else cx
                    val ny = if (cy > 2.0f) cy / inputImageSize else cy
                    val nw = if (w > 2.0f) w / inputImageSize else w
                    val nh = if (h > 2.0f) h / inputImageSize else h

                    // Map coordinates from the padded square back to the camera frame
                    val originalNx = ((nx * size) - padX) / bitmap.width
                    val originalNy = ((ny * size) - padY) / bitmap.height
                    val originalNw = (nw * size) / bitmap.width
                    val originalNh = (nh * size) / bitmap.height

                    candidateDetections.add(
                        DragonFruitDetection(
                            labelName,
                            maxScore,
                            RectF(
                                (originalNx - originalNw / 2f).coerceIn(0f, 1f),
                                (originalNy - originalNh / 2f).coerceIn(0f, 1f),
                                (originalNx + originalNw / 2f).coerceIn(0f, 1f),
                                (originalNy + originalNh / 2f).coerceIn(0f, 1f)
                            )
                        )
                    )
                }
            }

            val finalResults = applyNMS(candidateDetections)
            onResults(finalResults)
            onFrameAnalyzed?.invoke(finalResults, bitmap.width, bitmap.height)

        } catch (e: Exception) {
            Log.e("DragonFruit", "Inference error: ${e.message}")
        } finally {
            imageProxy.close()
        }
    }

    private fun applyNMS(detections: List<DragonFruitDetection>): List<DragonFruitDetection> {
        val sorted = detections.sortedByDescending { it.score }.toMutableList()
        val result = mutableListOf<DragonFruitDetection>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            result.add(best)
            sorted.removeAll { next -> calculateIoU(best.boundingBox, next.boundingBox) > iouThreshold }
            if (result.size >= 10) break
        }
        return result
    }

    private fun calculateIoU(box1: RectF, box2: RectF): Float {
        val x1 = maxOf(box1.left, box2.left)
        val y1 = maxOf(box1.top, box2.top)
        val x2 = minOf(box1.right, box2.right)
        val y2 = minOf(box1.bottom, box2.bottom)
        val inter = (x2 - x1).coerceAtLeast(0f) * (y2 - y1).coerceAtLeast(0f)
        val union = (box1.width() * box1.height()) + (box2.width() * box2.height()) - inter
        return if (union > 0) inter / union else 0f
    }

    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(1 * inputImageSize * inputImageSize * pixelSize * 4)
        buffer.order(ByteOrder.nativeOrder())
        val intValues = IntArray(inputImageSize * inputImageSize)
        bitmap.getPixels(intValues, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        if (isNCHW) {
            for (c in 0 until 3) {
                for (i in 0 until inputImageSize * inputImageSize) {
                    val v = intValues[i]
                    val color = when (c) {
                        0 -> (v shr 16) and 0xFF
                        1 -> (v shr 8) and 0xFF
                        else -> v and 0xFF
                    }
                    buffer.putFloat(color / 255.0f)
                }
            }
        } else {
            for (i in 0 until inputImageSize * inputImageSize) {
                val v = intValues[i]
                buffer.putFloat(((v shr 16) and 0xFF) / 255.0f)
                buffer.putFloat(((v shr 8) and 0xFF) / 255.0f)
                buffer.putFloat((v and 0xFF) / 255.0f)
            }
        }
        return buffer
    }
}