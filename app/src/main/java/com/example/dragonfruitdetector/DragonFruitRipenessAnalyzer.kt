package com.example.dragonfruitdetector

import android.graphics.Bitmap
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.core.graphics.scale

class DragonFruitRipenessAnalyzer(
    private val tfliteModel: Interpreter,
    private val onResult: (String, Float) -> Unit
) : ImageAnalysis.Analyzer {

    private val inputImageSize = 224  // adjust to your model's actual input size!
    private val pixelSize = 3  // RGB channels

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            // 1. Convert to Bitmap using the ImageProxy's built-in toBitmap()
            val bitmap = imageProxy.toBitmap()

            // 2. Resize to model input size using KTX extension
            val resizedBitmap = bitmap.scale(inputImageSize, inputImageSize, true)

            // 3. Convert Bitmap to ByteBuffer
            val inputBuffer = convertBitmapToByteBuffer(resizedBitmap)

            // 4. Run inference - Updated for 3 classes: [Ripe, Unripe, Background]
            // Note: Ensure this order matches your labels.txt from Teachable Machine
            val outputBuffer = Array(1) { FloatArray(3) }
            tfliteModel.run(inputBuffer, outputBuffer)

            // 5. Process result
            val ripeScore = outputBuffer[0][0]
            val unripeScore = outputBuffer[0][1]
            val backgroundScore = outputBuffer[0][2]

            val label: String
            val confidence: Float

            // If Background is the highest score, we show "Scanning..."
            if (backgroundScore > ripeScore && backgroundScore > unripeScore) {
                label = "Scanning"
                confidence = 0f
            } else {
                if (ripeScore > unripeScore) {
                    label = "Ripe"
                    confidence = ripeScore
                } else {
                    label = "Unripe"
                    confidence = unripeScore
                }
            }

            onResult(label, confidence)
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
                val value = intValues[pixel++] // ARGB
                buffer.putFloat(((value shr 16) and 0xFF).toFloat() / 255.0f) // R
                buffer.putFloat(((value shr 8) and 0xFF).toFloat() / 255.0f)  // G
                buffer.putFloat((value and 0xFF).toFloat() / 255.0f)         // B
            }
        }
        return buffer
    }
}