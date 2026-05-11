package com.example.dragonfruitdetector

import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.core.graphics.scale

data class DragonFruitDetection(
    val label: String,
    val score: Float,
    val boundingBox: RectF
)

class DragonFruitRipenessAnalyzer(
    private val interpreter: Interpreter,
    private val labels: List<String>,
    private val onResults: (List<DragonFruitDetection>) -> Unit
) : ImageAnalysis.Analyzer {

    private var inputImageSize = 224 
    private val pixelSize = 3
    private val confidenceThreshold = 0.50f

    init {
        try {
            val inputShape = interpreter.getInputTensor(0).shape()
            // YOLOv8 usually [1, 3, 640, 640] or [1, 640, 640, 3]
            // Classification usually [1, 224, 224, 3]
            if (inputShape.size >= 3) {
                inputImageSize = if (inputShape[1] > 3) inputShape[1] else inputShape[2]
                Log.d("DragonFruit", "Detected model input size: $inputImageSize")
            }
        } catch (e: Exception) {
            Log.e("DragonFruit", "Error detecting input size: ${e.message}")
        }
    }

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            try {
                val bitmap = imageProxy.toBitmap()
                val resizedBitmap = bitmap.scale(inputImageSize, inputImageSize, true)
                val inputBuffer = convertBitmapToByteBuffer(resizedBitmap)

                val outputTensor = interpreter.getOutputTensor(0)
                val shape = outputTensor.shape()
                
                val detections = mutableListOf<DragonFruitDetection>()

                // CASE 1: YOLOv8 Detection [1, 8, 8400] or similar
                if (shape.size == 3) {
                    val rows = shape[1]
                    val cols = shape[2]
                    val outputBuffer = Array(1) { Array(rows) { FloatArray(cols) } }
                    interpreter.run(inputBuffer, outputBuffer)

                    for (i in 0 until cols) {
                        var maxScore = 0f
                        var classIndex = -1
                        
                        // Assuming first 4 are box, rest are classes
                        for (c in 4 until rows) {
                            val score = outputBuffer[0][c][i]
                            if (score > maxScore) {
                                maxScore = score
                                classIndex = c - 4
                            }
                        }

                        if (maxScore > confidenceThreshold && classIndex != -1) {
                            val rawLabel = labels.getOrElse(classIndex) { "Fruit" }.uppercase()
                            
                            // Skip background
                            if (!rawLabel.contains("BACKGROUND")) {
                                val cx = outputBuffer[0][0][i]
                                val cy = outputBuffer[0][1][i]
                                val w = outputBuffer[0][2][i]
                                val h = outputBuffer[0][3][i]

                                detections.add(DragonFruitDetection(
                                    label = if (rawLabel.contains("OTHER")) "NOT A DRAGON FRUIT" else rawLabel,
                                    score = maxScore,
                                    boundingBox = RectF(
                                        (cx - w / 2f) / inputImageSize,
                                        (cy - h / 2f) / inputImageSize,
                                        (cx + w / 2f) / inputImageSize,
                                        (cy + h / 2f) / inputImageSize
                                    )
                                ))
                            }
                        }
                    }
                } 
                // CASE 2: Image Classification [1, 4]
                else if (shape.size == 2 && shape[1] >= 2) {
                    val numClasses = shape[1]
                    val outputBuffer = Array(1) { FloatArray(numClasses) }
                    interpreter.run(inputBuffer, outputBuffer)
                    
                    val scores = outputBuffer[0]
                    val maxIndex = scores.indices.maxByOrNull { scores[it] } ?: -1
                    
                    if (maxIndex != -1 && scores[maxIndex] > confidenceThreshold) {
                        val rawLabel = labels.getOrElse(maxIndex) { "Unknown" }.uppercase()
                        
                        if (!rawLabel.contains("BACKGROUND")) {
                            detections.add(DragonFruitDetection(
                                label = if (rawLabel.contains("OTHER")) "NOT A DRAGON FRUIT" else rawLabel,
                                score = scores[maxIndex],
                                boundingBox = RectF(0.1f, 0.1f, 0.9f, 0.9f)
                            ))
                        }
                    }
                }

                onResults(detections.sortedByDescending { it.score }.take(5))

            } catch (e: Exception) {
                Log.e("DragonFruit", "Analyzer error: ${e.message}")
            }
        }
        imageProxy.close()
    }

    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(1 * inputImageSize * inputImageSize * pixelSize * 4)
        buffer.order(ByteOrder.nativeOrder())
        val intValues = IntArray(inputImageSize * inputImageSize)
        bitmap.getPixels(intValues, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var pixel = 0
        repeat(inputImageSize) {
            repeat(inputImageSize) {
                val value = intValues[pixel++]
                buffer.putFloat(((value shr 16) and 0xFF) / 255.0f)
                buffer.putFloat(((value shr 8) and 0xFF) / 255.0f)
                buffer.putFloat((value and 0xFF) / 255.0f)
            }
        }
        return buffer
    }
}
