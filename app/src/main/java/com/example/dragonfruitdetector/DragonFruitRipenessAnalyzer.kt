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

    private val inputImageSize = 640 
    private val pixelSize = 3
    private val confidenceThreshold = 0.25f // Set back to 80%

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            try {
                val bitmap = imageProxy.toBitmap()
                val resizedBitmap = bitmap.scale(inputImageSize, inputImageSize, true)
                val inputBuffer = convertBitmapToByteBuffer(resizedBitmap)

                // YOLOv8 Output Shape: [1, 8, 8400]
                val outputBuffer = Array(1) { Array(8) { FloatArray(8400) } }
                interpreter.run(inputBuffer, outputBuffer)

                val detections = mutableListOf<DragonFruitDetection>()
                var highestFoundScore = 0f
                
                for (i in 0 until 8400) {
                    var maxScore = 0f
                    var classIndex = -1
                    
                    // Check Ripe (4), Unripe (5), Other (6). Background (7) is ignored.
                    for (c in 4 until 7) { 
                        if (outputBuffer[0][c][i] > maxScore) {
                            maxScore = outputBuffer[0][c][i]
                            classIndex = c - 4
                        }
                    }

                    if (maxScore > highestFoundScore) highestFoundScore = maxScore

                    if (maxScore > confidenceThreshold) {
                        val cx = outputBuffer[0][0][i]
                        val cy = outputBuffer[0][1][i]
                        val w = outputBuffer[0][2][i]
                        val h = outputBuffer[0][3][i]

                        val left = (cx - w / 2f) / inputImageSize
                        val top = (cy - h / 2f) / inputImageSize
                        val right = (cx + w / 2f) / inputImageSize
                        val bottom = (cy + h / 2f) / inputImageSize

                        val label = when(classIndex) {
                            0 -> "RIPE"
                            1 -> "UNRIPE"
                            2 -> "NOT A DRAGON FRUIT"
                            else -> "UNKNOWN"
                        }

                        detections.add(DragonFruitDetection(
                            label = label,
                            score = maxScore,
                            boundingBox = RectF(left, top, right, bottom)
                        ))
                    }
                }

                // Log the highest score found in this frame to help debugging
                if (detections.isEmpty()) {
                    Log.d("DragonFruit", "No detections > 80%. Highest score seen: ${"%.2f".format(highestFoundScore)}")
                }

                val results = detections.sortedByDescending { it.score }.take(5)
                onResults(results)

            } catch (e: Exception) {
                Log.e("DragonFruit", "YOLO Parsing error", e)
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
